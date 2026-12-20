/*
 * Copyright (C) Photon Vision.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package org.photonvision.server;

import io.avaje.json.JsonException;
import io.avaje.jsonb.Json;
import io.avaje.jsonb.Jsonb;
import io.avaje.jsonb.jackson.JacksonAdapter;
import io.javalin.websocket.WsBinaryMessageContext;
import io.javalin.websocket.WsCloseContext;
import io.javalin.websocket.WsConnectContext;
import io.javalin.websocket.WsContext;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import org.jetbrains.annotations.Nullable;
import org.msgpack.jackson.dataformat.MessagePackFactory;
import org.photonvision.common.dataflow.DataChangeDestination;
import org.photonvision.common.dataflow.DataChangeService;
import org.photonvision.common.dataflow.events.IncomingWebSocketEvent;
import org.photonvision.common.hardware.HardwareManager;
import org.photonvision.common.logging.LogGroup;
import org.photonvision.common.logging.Logger;

@SuppressWarnings("rawtypes")
public class DataSocketHandler {
    private final Logger logger = new Logger(DataSocketHandler.class, LogGroup.WebServer);
    private final List<WsContext> users = new CopyOnWriteArrayList<>();
    private final JacksonAdapter adapter =
            JacksonAdapter.builder()
                    .jsonFactory(new MessagePackFactory())
                    .serializeEmpty(true)
                    .build();
    private final Jsonb msgpackJsonb = Jsonb.builder().adapter(adapter).build();
    private final DataChangeService dcService = DataChangeService.getInstance();

    @SuppressWarnings("FieldCanBeLocal")
    private final UIOutboundSubscriber uiOutboundSubscriber = new UIOutboundSubscriber(this);

    private static class ThreadSafeSingleton {
        private static final DataSocketHandler INSTANCE = new DataSocketHandler();
    }

    public static DataSocketHandler getInstance() {
        return DataSocketHandler.ThreadSafeSingleton.INSTANCE;
    }

    private DataSocketHandler() {
        // Subscribe outgoing messages to the data change service
        dcService.addSubscribers(uiOutboundSubscriber, new UIInboundSubscriber());
    }

    public void onConnect(WsConnectContext context) {
        users.add(context);
        context.session.setIdleTimeout(Duration.ofMillis(5000));
        var remote = (InetSocketAddress) context.session.getRemoteAddress();
        var host = remote.getAddress().toString() + ":" + remote.getPort();
        logger.info("New websocket connection from " + host);
        dcService.publishEvent(
                new IncomingWebSocketEvent<>(
                        DataChangeDestination.DCD_GENSETTINGS, "userConnected", context));
    }

    protected void onClose(WsCloseContext context) {
        users.remove(context);
        var remote = (InetSocketAddress) context.session.getRemoteAddress();
        // Remote can be null if server is being closed for restart
        if (remote != null) {
            var host = remote.getAddress().toString() + ":" + remote.getPort();
            var reason =
                    context.reason() != null ? context.reason() : "Connection closed by client";
            logger.info("Closing websocket connection from " + host + " for reason: " + reason);
        } else {
            logger.info("Closing websockets for user " + context.sessionId());
        }
    }

    @Json
    static record WSMessage(
            @Nullable String cameraUniqueName, @Json.Unmapped Map<String, Object> properties) {}

    @Json
    static record WSPipelineSettings(
            String cameraUniqueName, @Json.Unmapped Map<String, Object> settings) {}

    @SuppressWarnings({"unchecked"})
    public void onBinaryMessage(WsBinaryMessageContext context) {
        try {
            var message = msgpackJsonb.type(WSMessage.class).fromJson(context.data());

            for (Map.Entry<String, Object> entry : message.properties.entrySet()) {
                try {
                    var entryKey = entry.getKey();
                    var entryValue = entry.getValue();
                    var socketMessageType = DataSocketMessageType.fromEntryKey(entryKey);

                    logger.trace(
                            "Got WS message: ["
                                    + socketMessageType
                                    + "] ==> ["
                                    + entryKey
                                    + "], ["
                                    + entryValue
                                    + "]");

                    if (socketMessageType == null) {
                        logger.warn("Got unknown socket message type: " + entryKey);
                        continue;
                    }

                    switch (socketMessageType) {
                        case SMT_CHANGEBRIGHTNESS ->
                                HardwareManager.getInstance()
                                        .setBrightnessPercent(((Long) entryValue).intValue());
                        case SMT_PIPELINESETTINGCHANGE -> {
                            WSPipelineSettings changedPipelineSettings =
                                    msgpackJsonb
                                            .type(WSPipelineSettings.class)
                                            .fromObject(entryValue);

                            for (var dataEntry : changedPipelineSettings.settings.entrySet()) {
                                dcService.publishEvent(
                                        new IncomingWebSocketEvent(
                                                DataChangeDestination.DCD_ACTIVEPIPELINESETTINGS,
                                                dataEntry.getKey(),
                                                dataEntry.getValue(),
                                                changedPipelineSettings.cameraUniqueName,
                                                context));
                            }
                        }
                        default ->
                                dcService.publishEvent(
                                        new IncomingWebSocketEvent<>(
                                                DataChangeDestination.DCD_ACTIVEMODULE,
                                                socketMessageType.dataMessageName(),
                                                msgpackJsonb
                                                        .type(socketMessageType.dataType())
                                                        .fromObject(entryValue),
                                                message.cameraUniqueName,
                                                context));
                    }
                } catch (Exception e) {
                    logger.error("Failed to parse message!", e);
                }
            }
        } catch (IllegalStateException | JsonException e) {
            logger.error("Failed to deserialize message!", e);
        }
    }

    private void sendMessage(ByteBuffer b, WsContext user) {
        if (user.session.isOpen()) {
            user.send(b);
        }
    }

    public void broadcastMessage(Object message, WsContext userToSkip) throws JsonException {
        ByteBuffer b = ByteBuffer.wrap(msgpackJsonb.toJsonBytes(message));

        if (userToSkip == null) {
            for (WsContext user : users) {
                sendMessage(b, user);
            }
        } else {
            var skipUserPort =
                    ((InetSocketAddress) userToSkip.session.getRemoteAddress()).getPort();
            for (WsContext user : users) {
                var userPort = ((InetSocketAddress) user.session.getRemoteAddress()).getPort();
                if (userPort != skipUserPort) {
                    sendMessage(b, user);
                }
            }
        }
    }
}

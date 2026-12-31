###################################################################################
# MIT License
#
# Copyright (c) PhotonVision
#
# Permission is hereby granted, free of charge, to any person obtaining a copy
# of this software and associated documentation files (the "Software"), to deal
# in the Software without restriction, including without limitation the rights
# to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
# copies of the Software, and to permit persons to whom the Software is
# furnished to do so, subject to the following conditions:
#
# The above copyright notice and this permission notice shall be included in all
# copies or substantial portions of the Software.
#
# THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
# IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
# FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
# AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
# LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
# OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
# SOFTWARE.
###################################################################################

import math

import telemetry
import wpilib
import wpilib.simulation
import wpilib_drivers
import wpimath
import wpimath.units

kWheelRadius = 0.0508
kEncoderResolution = 4096
kModuleMaxAngularVelocity = math.pi
kModuleMaxAngularAcceleration = math.tau


class SwerveModule:
    def __init__(
        self,
        driveMotorChannel: int,
        turningMotorChannel: int,
        driveEncoderChannelA: int,
        driveEncoderChannelB: int,
        turningEncoderChannelA: int,
        turningEncoderChannelB: int,
        moduleNumber: int,
    ) -> None:
        """Constructs a SwerveModule with a drive motor, turning motor, drive encoder and turning encoder.

        :param driveMotorChannel:      PWM output for the drive motor.
        :param turningMotorChannel:    PWM output for the turning motor.
        :param driveEncoderChannelA:   DIO input for the drive encoder channel A
        :param driveEncoderChannelB:   DIO input for the drive encoder channel B
        :param turningEncoderChannelA: DIO input for the turning encoder channel A
        :param turningEncoderChannelB: DIO input for the turning encoder channel B
        """
        self.moduleNumber = moduleNumber
        self.desiredVelocity = wpimath.SwerveModuleVelocity()

        self.driveMotor = wpilib_drivers.PWMSparkMax(driveMotorChannel)
        self.turningMotor = wpilib_drivers.PWMSparkMax(turningMotorChannel)

        self.driveEncoder = wpilib.QuadratureEncoder(
            driveEncoderChannelA, driveEncoderChannelB
        )
        self.turningEncoder = wpilib.QuadratureEncoder(
            turningEncoderChannelA, turningEncoderChannelB
        )

        # Gains are for example purposes only - must be determined for your own robot!
        self.drivePIDController = wpimath.PIDController(10, 0, 0)

        # Gains are for example purposes only - must be determined for your own robot!
        self.turningPIDController = wpimath.PIDController(30, 0, 0)

        # Gains are for example purposes only - must be determined for your own robot!
        self.driveFeedforward = wpimath.SimpleMotorFeedforwardMeters(1, 3)
        self.turnFeedforward = wpimath.SimpleMotorFeedforwardMeters(1, 0.7)

        # Set the distance per pulse for the drive encoder. We can simply use the
        # distance traveled for one rotation of the wheel divided by the encoder
        # resolution.
        self.driveEncoder.set_distance_per_pulse(
            math.tau * kWheelRadius / kEncoderResolution
        )

        # Set the distance (in this case, angle) in radians per pulse for the turning encoder.
        # This is the the angle through an entire rotation (2 * pi) divided by the
        # encoder resolution.
        self.turningEncoder.set_distance_per_pulse(math.tau / kEncoderResolution)

        # Limit the PID Controller's input range between -pi and pi and set the input
        # to be continuous.
        self.turningPIDController.enable_continuous_input(-math.pi, math.pi)

        # Simulation Support
        self.simDriveEncoder = wpilib.simulation.QuadratureEncoderSim(self.driveEncoder)
        self.simTurningEncoder = wpilib.simulation.QuadratureEncoderSim(
            self.turningEncoder
        )
        self.simDrivingMotor = wpilib.simulation.PWMMotorControllerSim(
            driveMotorChannel
        )
        self.simTurningMotor = wpilib.simulation.PWMMotorControllerSim(
            turningMotorChannel
        )
        self.simDrivingMotorFilter = wpimath.LinearFilter.single_pole_iir(0.1, 0.02)
        self.simTurningMotorFilter = wpimath.LinearFilter.single_pole_iir(0.0001, 0.02)
        self.simTurningEncoderPos = 0.0
        self.simDrivingEncoderPos = 0.0

    def getVelocity(self) -> wpimath.SwerveModuleVelocity:
        """Returns the current state of the module.

        :returns: The current state of the module.
        """
        return wpimath.SwerveModuleVelocity(
            self.driveEncoder.get_rate(),
            wpimath.Rotation2d(self.turningEncoder.get_distance()),
        )

    def getPosition(self) -> wpimath.SwerveModulePosition:
        """Returns the current position of the module.

        :returns: The current position of the module.
        """
        return wpimath.SwerveModulePosition(
            self.driveEncoder.get_distance(),
            wpimath.Rotation2d(self.turningEncoder.get_distance()),
        )

    def setDesiredVelocity(self, desiredVelocity: wpimath.SwerveModuleVelocity) -> None:
        """Sets the desired state for the module.

        :param desiredVelocity: Desired state with speed and angle.
        """
        encoderRotation = wpimath.Rotation2d(self.turningEncoder.get_distance())

        # Optimize the reference state to avoid spinning further than 90 degrees
        self.desiredVelocity = desiredVelocity.optimize(encoderRotation)

        # Scale speed by cosine of angle error. This scales down movement perpendicular to the desired
        # direction of travel that can occur when modules change directions. This results in smoother
        # driving.
        self.desiredVelocity.velocity *= (
            self.desiredVelocity.angle - encoderRotation
        ).cos()

        # Calculate the drive output from the drive PID controller.
        driveOutput = self.drivePIDController.calculate(
            self.driveEncoder.get_rate(), self.desiredVelocity.velocity
        )

        driveFeedforward = self.driveFeedforward.calculate(
            self.desiredVelocity.velocity
        )

        # Calculate the turning motor output from the turning PID controller.
        turnOutput = self.turningPIDController.calculate(
            self.turningEncoder.get_distance(), self.desiredVelocity.angle.radians()
        )

        turnFeedforward = self.turnFeedforward.calculate(
            self.turningPIDController.get_setpoint()
        )

        self.driveMotor.set_voltage(driveOutput + driveFeedforward)
        self.turningMotor.set_voltage(turnOutput + turnFeedforward)

    def getAbsoluteHeading(self) -> wpimath.Rotation2d:
        return wpimath.Rotation2d(self.turningEncoder.get_distance())

    def log(self) -> None:
        state = self.getVelocity()

        table = "Module " + str(self.moduleNumber) + "/"
        telemetry.log(
            table + "Steer Degrees",
            math.degrees(wpimath.angle_modulus(state.angle.radians())),
        )
        telemetry.log(
            table + "Steer Target Degrees",
            math.degrees(self.turningPIDController.get_setpoint()),
        )
        telemetry.log(table + "Drive Velocity Feet", state.velocity_fps)
        telemetry.log(
            table + "Drive Velocity Target Feet", self.desiredVelocity.velocity_fps
        )
        telemetry.log(table + "Drive Throttle", self.driveMotor.get_throttle() * 12.0)
        telemetry.log(table + "Steer Throttle", self.turningMotor.get_throttle() * 12.0)

    def simulationPeriodic(self) -> None:
        driveVoltage = (
            self.simDrivingMotor.get_throttle()
            * wpilib.RobotController.get_battery_voltage()
        )
        turnVoltage = (
            self.simTurningMotor.get_throttle()
            * wpilib.RobotController.get_battery_voltage()
        )
        driveSpdRaw = (
            driveVoltage / 12.0 * self.driveFeedforward.max_achievable_velocity(12.0, 0)
        )
        turnSpdRaw = (
            turnVoltage / 12.0 * self.turnFeedforward.max_achievable_velocity(12.0, 0)
        )
        driveSpd = self.simDrivingMotorFilter.calculate(driveSpdRaw)
        turnSpd = self.simTurningMotorFilter.calculate(turnSpdRaw)
        self.simDrivingEncoderPos += 0.02 * driveSpd
        self.simTurningEncoderPos += 0.02 * turnSpd
        self.simDriveEncoder.set_distance(self.simDrivingEncoderPos)
        self.simDriveEncoder.set_rate(driveSpd)
        self.simTurningEncoder.set_distance(self.simTurningEncoderPos)
        self.simTurningEncoder.set_rate(turnSpd)

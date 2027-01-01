---
myst:
  substitutions:
    led_loader: |
      ```{image} images/led.svg
      :height: 0
      ```
    led: |
      ```{raw} html
      <svg class="led" height="30" width="30">
        <use href="../../_images/led.svg#led"/>
      </svg>
      ```
---
<!-- markdownlint-disable-next-line MD033 MD041 -->
<style>
  /* colors */

  .anti-yellow > svg.led {
    --on-color: transparent;
    --off-color: yellow;
  }
 .anti-red > svg.led {
    --on-color: transparent;
    --off-color: red;
  }

  .green > svg.led, .green.led-bar {
    --on-color: limegreen;
  }
  .blue > svg.led, .blue.led-bar {
    --on-color: blue;
  }
  .yellow > svg.led, .yellow.led-bar {
    --on-color: yellow;
  }
  .red > svg.led, .red.led-bar {
    --on-color: red;
  }
  .magenta > svg.led, .magenta.led-bar {
    --on-color: magenta;
  }
  .orange > svg.led, .orange.led-bar {
    --on-color: orange;
  }
  .cyan > svg.led, .cyan.led-bar {
    --on-color: cyan;
  }
  .warning.led-bar {
    --overlay-color: yellow;
  }

  /* classic LEDS */
  svg.led {
    --off-color: transparent;
    color: var(--on-color);
  }

  @keyframes led-blink {
    66% {
      color: var(--off-color);
    }
  }

  :not(.solid) > svg.led {
    animation: led-blink 0.45s steps(1) infinite;
  }

  @keyframes led-even-blink {
    50% {
      color: var(--off-color);
    }
  }

  :not(.solid).fast > svg.led {
    animation-name: led-even-blink;
    animation-duration: 150ms;
  }

  :not(.solid).error > svg.led {
    animation-name: led-even-blink;
    animation-duration: 0.90s;
  }

  .off > svg.led {
    color: var(--off-color);
  }

  /* LED bars */

  .led-bar {
    display: block;
    box-sizing: border-box;
    width: calc(20px * 11);
    height: 14px;
    border: 2px solid black;
    border-radius: 7px;
    overflow: clip;
    background: darkgrey;
    --off-color: transparent;
  }

  .led-bar::before {
    content: "";
    display: block;
    width: 100%;
    height: 100%;
    background: var(--on-color);
    animation: 2s infinite cubic-bezier(0.37, 0, 0.63, 1);
  }

  .led-bar.throb::before {
    animation-name: led-bar-throb;
  }

  @keyframes led-bar-throb {
    0%, 100% {
      background: var(--off-color);
    }
    50% {
      background: var(--on-color);
    }
  }

  .led-bar.phaser::before {
    background: linear-gradient(
      to right,
      transparent 15%,
      var(--on-color) 50%,
      transparent 65%
    );
    position: relative;
    left: 0%;
    animation-name: led-bar-phaser;
  }

  @keyframes led-bar-phaser {
    0%, 100% {
      transform: scaleX(-1);
    }
    25% {
      left: -50%;
    }
    50% {
      transform: scaleX(1);
    }
    75% {
      left: 50%;
    }
  }

  .led-bar.blink::before {
    animation-name: led-bar-blink;
    animation-timing-function: steps(1);
  }

  @keyframes led-bar-blink {
    60% {
      background: var(--off-color);
    }
  }

  .led-bar.off::before {
    content: initial;
  }

  .led-bar::after {
    display: block;
    width: 100%;
    height: 100%;
    position: relative;
    /* top: -100%; */
    background: transparent;
    animation: 2s infinite;
  }

  .led-bar.warning::after {
    content: "";
    --on-color: var(--overlay-color);
    animation-name: led-bar-double-blink;
    animation-timing-function: steps(1);
  }

  @keyframes led-bar-double-blink {
    30%, 60% {
      background: linear-gradient(
        to right,
        var(--on-color),
        var(--on-color) 8%,
        transparent 15%,
        transparent 85%,
        var(--on-color) 92%,
        var(--on-color)
      );
    }
    40%, 70% {
      background: transparent;
    }
  }

  .led-bar.error::before {
    background: linear-gradient(
      to right,
      var(--on-color) 10%,
      red 20%,
      red 80%,
      var(--on-color) 90%
    );
    --off-color: linear-gradient(
      to right,
      var(--on-color) 10%,
      transparent 20%,
      transparent 80%,
      var(--on-color) 90%
    );
  }

.if-reduced-motion {
  display: none;
}

@media(prefers-reduced-motion: reduce) {
  svg.led:not(:hover), .led-bar:not(:hover)::before, .led-bar:not(:hover)::after {
    animation: none;
  }

  .if-reduced-motion {
    display: unset;
  }
}

</style>

# Status LEDs

PhotonVision has support for multiple kinds of status LEDs. Make sure you reference the correct table for the type present on your hardware. [Hover over the previews to play their animations.]{.if-reduced-motion}

## Addressable LEDs

Used on Luma P2

This applies to all types of addressable LEDs (APA102/SK9822)

 Color  | Pattern       | Preview                     | Status
--------|---------------|:---------------------------:|-----------------------------------------------
 Green  | Phaser        | []{.led-bar .green .phaser} | No targets visible
 Blue   | Solid         | []{.led-bar .blue}          | Targets visible
 Yellow | Blink overlay | []{.led-bar .off .warning}  | NT Disconnected
 Red    | Blink         | []{.led-bar .red .blink }   | Error pattern, check the next table
 Off    | N/A           | []{.led-bar .off}           | No power or initialization fault, not running

### Addressable LED Error Patterns

All error patterns have a red center accompanied by another color indicating the error category. Further details about each error can be found in the PhotonVision logs.

 Outer color | Preview                              | Status
-------------|:------------------------------------:|-----------------------------------------------
 Magenta     | []{.led-bar .magenta .error .blink}  | Camera disconnected
 Orange      | []{.led-bar .orange .error .blink}   | Camera mismatch
 Yellow      | []{.led-bar .yellow .error .blink}   | Network name conflict, check the names of other PV instances and cameras
 Cyan        | []{.led-bar .cyan .error .blink}     | Pipeline error, something is misconfigured or corrupted
 Red         | []{.led-bar .red .blink}             | Initializing or faulted, not running

## RGB LEDs

 Color       | Flashing | Preview                                | Status
-------------|----------|:--------------------------------------:|-----------------------------------------------
 Green       | Yes      | [{{ led }}]{.green}                    | Running normally, no targets visible
 Blue        | No       | [{{ led }}]{.solid .blue}              | Running normally, targets visible
 Yellow      | Yes      | [{{ led }}]{.yellow}                   | NT Disconnected, no targets visible
 Blue        | Yes      | [{{ led }}]{.blue}                     | NT Disconnected, targets visible
 Red         | Yes      | [{{ led }}]{.anti-red .error}          | Error pattern, check the next table
 Off         | No       | [{{ led }}]{.off}                      | No power or initialization fault, not running

### RGB LED Error Patterns

All error patterns alternate blinking between red and another color indicating the error category. Further details about each error can be found in the PhotonVision logs.

 Additional Color | Preview                                | Status
------------------|:--------------------------------------:|-----------------------------------------------
 Magenta      | [{{ led }}]{.magenta .anti-red .error} | Camera disconnected or mismatch
 Yellow       | [{{ led }}]{.yellow .anti-red .error}  | Network name conflict, check the names of other PV instances and cameras
 Red/Cyan         | [{{ led }}]{.cyan .anti-red .error}    | Pipeline error, something is misconfigured or corrupted
 Red              | [{{ led }}]{.anti-red .error}          | Initializing or faulted, not running

## Green and Yellow LEDs

Used on Limelight 1, 2, 2+, 3, 3G, and 3A

Green and Yellow LED patterns may be active at the same time

 Color  | Pattern        | Preview                                                     | Status
--------|----------------|:-----------------------------------------------------------:|-------------------------------------------------
 Green  | Slow Flashing  | [{{ led }}]{.green} [{{ led }}]{.off}                       | No targets visible
 Green  | Quick Flashing | [{{ led }}]{.fast .green} [{{ led }}]{.off}                 | Targets visible
 Yellow | Flashing       | [{{ led }}]{.off} [{{ led }}]{.yellow}                      | NT Disconnected
 Yellow | Solid          | [{{ led }}]{.off} [{{ led }}]{.solid .yellow}               | NT Connected
 Both   | Alternating    | [{{ led }}]{.green .error} [{{ led }}]{.anti-yellow .error} | Initializing or faulted, not running
 Both   | Off            | [{{ led }}]{.off} [{{ led }}]{.off}                         | No power or initialization fault, not running

{{ led_loader }}

# SKALA-4 Reactor Interface (Java)

A SKALA-inspired control-room game implemented with Java Swing.

## Features
- Full-HD oriented control panel layout (works on 1920x1080 and scales down).
- Rugged/weathered industrial UI skin with gradients, grime, scratches, and dirt-like texture overlays.
- Improved core array visuals with a denser channel matrix, rod overlays, and rod-dependent particle emission from the core.
- Dedicated rod insertion depth visualizer panel.
- Live detailed pixel-art reactor/power-plant view with:
  - sunset sky and mountain background
  - high-pressure steam behavior
  - red-hot reactor glow at high temperature
  - ruin state after explosion
- Needle-printer style event log with SKALA-like periodic telemetry.
- Analog-style textured gauges replace flat numeric readouts for key process metrics.
- Rugged rotary knob controls replace standard slider widgets for process input dials.
- Rendering/update loop runs at ~15 FPS for smoother visuals while simulation speed still follows time-scale.
- Time Scale control dial (`25%` to `300%`) where `100%` is real-time.
- 15-minute simulation round with two endings:
  - Controlled shutdown (good ending)
  - Reactor failure (bad ending)
- Full-window explosion smoke/fire particle sequence before failure end message.
- ECCS emergency cooling is now limited and cooldown-gated to avoid spam exploits.
- Incident factor modeling includes positive void coefficient effects, xenon poisoning dynamics, low control-rod margin penalties, turbine rundown instability, interlock bypass risk, and a brief AZ-5 graphite-tip transient.
- In-app Help button with a much larger operator guide, incident factors, and survival strategies.
- Fuel-rod emission particle system with neutron/ion/steam-like particles that increase dramatically during runaway conditions.
- Expanded telemetry with coolant flow, xenon, void coefficient, and rod-margin indicators.
- Harder, more simulation-oriented dynamics with escalating instability and nonlinear runaway behavior.

## Run
```bash
javac src/SkalaChernobylGame.java
java -cp src SkalaChernobylGame
```

## Notes
This is a fictionalized educational game. The model is intentionally simplified and should not be interpreted as a real reactor operation tool.

# LimitMesh v1.4.8

Released 2026-12-23.

## Container security

- Publish a dedicated Alpine 3.25.1 Java 21 runtime image with BusyBox, BusyBox shell and SSL client upgraded to at least 1.38.0-r13.
- Build the application runtime directly from the pinned Alpine image with the same Java and BusyBox requirements.
- Retain non-root execution and the container health check.

## Upgrade

Use the v1.4.8 JAR or Docker image with your existing Redis and application configuration. Java 21 is required.

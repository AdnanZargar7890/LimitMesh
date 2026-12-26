# Multi-stage Docker build for LimitMesh
# Build stage
FROM eclipse-temurin:21.0.13_9-jdk AS build

# Set working directory
WORKDIR /app

# Copy the entire project
COPY . .

# Make mvnw executable and build the application
RUN chmod +x mvnw && ./mvnw package -DskipTests -B

FROM alpine:3.25.1@sha256:deacde40308b959536d03736c06b3d40e090189155a25fe244ec5c606cf9dc2e AS runtime

# Build a reusable, patched runtime image for the application.
RUN apk upgrade --no-cache && \
    apk add --no-cache openjdk21-jre-headless \
        'busybox>=1.38.0-r13' 'busybox-binsh>=1.38.0-r13' 'ssl_client>=1.38.0-r13' && \
    addgroup -S -g 10001 appuser && \
    adduser -S -D -H -u 10001 -G appuser appuser

# Set working directory
WORKDIR /app

# Copy the built JAR with its final ownership, avoiding an extra writable layer.
COPY --from=build --chown=appuser:appuser /app/target/*.jar app.jar

# Switch to non-root user
USER appuser

# Expose port
EXPOSE 8080

# Configure JVM options for containerized environment
ENV JAVA_OPTS="-Djava.security.egd=file:/dev/./urandom -Xmx512m -Xms256m"

# Health check
HEALTHCHECK --interval=30s --timeout=3s --start-period=5s --retries=3 \
    CMD wget -q --spider http://localhost:8080/actuator/health || exit 1

# Start the application with graceful shutdown
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]

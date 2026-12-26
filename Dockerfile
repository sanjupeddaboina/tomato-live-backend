# ==========================================
# Stage 1: Build the Spring Boot application
# ==========================================

FROM maven:3.9-eclipse-temurin-17 AS builder

WORKDIR /build

# Download dependencies separately for layer caching
COPY pom.xml .

RUN mvn -B -ntp dependency:go-offline

# Copy application source code
COPY src ./src

# Build the executable Spring Boot JAR
RUN mvn -B -ntp clean package -DskipTests


# ==========================================
# Stage 2: Production runtime
# ==========================================

FROM eclipse-temurin:17-jre-jammy AS runtime

WORKDIR /app

# Create a dedicated non-root application user
RUN groupadd --system tomato \
    && useradd --system \
        --gid tomato \
        --home-dir /app \
        --shell /usr/sbin/nologin \
        tomato

# Copy only the executable application JAR
COPY --from=builder --chown=tomato:tomato \
    /build/target/*.jar /app/app.jar

# Run application without root privileges
USER tomato:tomato

# Application HTTP port
EXPOSE 8080

# Container-aware JVM configuration
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError"

# Start Spring Boot
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
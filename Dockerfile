# ---------- Stage 1: build the JAR ----------
# Has Maven + JDK. Big image, but it's thrown away after the build.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app

# Copy only pom.xml first and download dependencies.
# Docker caches this layer, so later builds skip the download unless pom.xml changes.
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

# Now copy the code and build. Tests run with `mvn test` outside Docker.
COPY src ./src
RUN mvn -B -q package -DskipTests

# ---------- Stage 2: run the JAR ----------
# Only a Java runtime (no Maven, no source code) = much smaller, safer image.
FROM eclipse-temurin:21-jre
WORKDIR /app

# Don't run as root inside the container
RUN useradd --system --no-create-home appuser
USER appuser

COPY --from=build /app/target/food-delivery-monolith-1.0.0.jar app.jar

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]

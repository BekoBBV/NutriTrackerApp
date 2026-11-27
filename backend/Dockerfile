# NutriScan backend image (used by Render). Build context = the backend/ folder.
#
# Two stages: a big JDK image compiles the app, a small JRE image only runs it.
# The final image contains no source code, no Maven and no build tools.

# ---------- 1. Build ----------
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app

# Copy only the Maven files first and download dependencies: Docker caches this layer,
# so a code change doesn't re-download every library.
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -B -q dependency:go-offline

COPY src/ src/
# Tests run on the developer's PC before pushing (./mvnw test); the image build only packages.
RUN ./mvnw -B -q package -DskipTests

# ---------- 2. Run ----------
FROM eclipse-temurin:21-jre
WORKDIR /app

# Don't run as root inside the container.
RUN useradd --system --uid 10001 nutriscan
COPY --from=build /app/target/nutriscan-*.jar app.jar
USER nutriscan

# Render's free instance: 512 MB RAM, 0.1 CPU.
#  MaxRAMPercentage=70   -> heap ~360 MB, leaving room for metaspace, threads and the OS
#  UseSerialGC           -> the smallest, simplest garbage collector (one CPU anyway)
#  TieredStopAtLevel=1   -> faster startup on a slow CPU (less JIT optimisation, fine for this app)
#  ExitOnOutOfMemoryError-> crash and let Render restart, instead of limping on
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=70 -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -XX:+ExitOnOutOfMemoryError"

# Documentation only: Render routes traffic to $PORT (10000 by default), see server.port.
EXPOSE 10000
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

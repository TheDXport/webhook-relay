# ---- Stage 1: build the jar (has the full JDK and Maven) ----
FROM eclipse-temurin:25-jdk AS build
WORKDIR /app

# Copy only the build files first. Docker caches this layer, so libraries are
# downloaded again only when pom.xml changes, not on every code change.
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN ./mvnw -B -q dependency:go-offline

COPY src src
# Tests already ran in CI (and they need Docker themselves), so skip them here.
RUN ./mvnw -B -q package -DskipTests

# ---- Stage 2: the image you ship (just a Java runtime and your jar) ----
FROM eclipse-temurin:25-jre
WORKDIR /app

# Run as a normal user, not root, so a bug in the app can't take over the container.
RUN groupadd --system app && useradd --system --gid app app
COPY --from=build /app/target/*.jar app.jar
USER app

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
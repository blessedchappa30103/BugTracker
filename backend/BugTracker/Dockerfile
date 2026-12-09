FROM eclipse-temurin:27-jdk AS build

WORKDIR /app

COPY gradlew .
COPY gradle/ gradle/
COPY build.gradle.kts settings.gradle.kts ./

RUN chmod +x gradlew

COPY src/ src/

RUN ./gradlew --no-daemon bootJar


FROM eclipse-temurin:27-jre AS runtime

WORKDIR /app

RUN groupadd --system bugtracker \
    && useradd --system --gid bugtracker bugtracker \
    && mkdir -p /app/uploads \
    && chown -R bugtracker:bugtracker /app

COPY --from=build --chown=bugtracker:bugtracker \
    /app/build/libs/*.jar /app/app.jar

USER bugtracker

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
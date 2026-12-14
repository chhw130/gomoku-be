FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace
COPY gradlew settings.gradle build.gradle ./
COPY gradle gradle
RUN ./gradlew dependencies --no-daemon > /dev/null
COPY src src
RUN ./gradlew bootJar --no-daemon

FROM eclipse-temurin:21-jre
RUN useradd --system --no-create-home gomoku
WORKDIR /app
COPY --from=build /workspace/build/libs/backend-0.0.1-SNAPSHOT.jar app.jar
USER gomoku
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]

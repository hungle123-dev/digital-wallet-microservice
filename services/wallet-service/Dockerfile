# syntax=docker/dockerfile:1
FROM eclipse-temurin:25-jdk AS build
WORKDIR /workspace
COPY .mvn .mvn
COPY mvnw pom.xml ./
COPY platform platform
COPY services services
RUN --mount=type=cache,target=/root/.m2 \
    sh ./mvnw -B -q -pl services/wallet-service -am package -DskipTests -Dspotless.check.skip
RUN java -Djarmode=tools -jar services/wallet-service/target/wallet-service-*.jar \
    extract --layers --destination extracted --application-filename app.jar

FROM eclipse-temurin:25-jre-alpine
# The base image lags behind Alpine's security fixes.
RUN apk upgrade --no-cache && addgroup -S -g 10001 app && adduser -S -u 10001 -G app app
WORKDIR /app
COPY --from=build /workspace/extracted/dependencies/ ./
COPY --from=build /workspace/extracted/spring-boot-loader/ ./
COPY --from=build /workspace/extracted/snapshot-dependencies/ ./
COPY --from=build /workspace/extracted/application/ ./
USER 10001
# Containers log JSON; a local run keeps the readable format.
ENV LOGGING_STRUCTURED_FORMAT_CONSOLE=ecs
EXPOSE 8082 9082
HEALTHCHECK --interval=5s --timeout=3s --start-period=60s --retries=3 \
    CMD ["wget", "-q", "-O", "/dev/null", "http://127.0.0.1:9082/actuator/health/readiness"]
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-XX:+ExitOnOutOfMemoryError", "-jar", "app.jar"]

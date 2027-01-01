# The jar is the same for every platform, so it is built without emulation.
FROM --platform=$BUILDPLATFORM eclipse-temurin:21.0.13.1_2-jdk@sha256:a23dfdaf46f0fed2a5332565fe504fc02cfe0149ca68f6a58722ab96020cf68d AS build
WORKDIR /build
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN ./mvnw -B -q dependency:go-offline
COPY src src
# The tests need Docker. CI runs them before the image is built.
RUN ./mvnw -B -q package -DskipTests \
    && java -Djarmode=tools -jar target/*.jar extract --destination extracted \
    && mv extracted/*.jar extracted/app.jar

FROM eclipse-temurin:21.0.13.1_2-jre-alpine@sha256:5d7689f47d670aca766b9503a70bccc2d73b4eb9221ae8f714ae958313c4ce70
# Security fixes that are newer than the base image.
RUN apk upgrade --no-cache
WORKDIR /app
# The libraries change rarely, so most updates only download the small layer after them.
COPY --from=build /build/extracted/lib lib
COPY --from=build /build/extracted/app.jar app.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]

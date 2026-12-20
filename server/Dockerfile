FROM eclipse-temurin:17-jdk AS build
WORKDIR /src
COPY . .
RUN chmod +x gradlew && ./gradlew --no-daemon installDist

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /src/build/install/passnote-server/ /app/
EXPOSE 8080
ENTRYPOINT ["/app/bin/passnote-server"]

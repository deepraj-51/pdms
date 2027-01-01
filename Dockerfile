FROM eclipse-temurin:21-jdk-jammy AS build
WORKDIR /build
COPY mvnw pom.xml ./
COPY .mvn .mvn
COPY src/main src/main
RUN --mount=type=cache,target=/root/.m2 sh mvnw -B -ntp -DskipTests package

FROM eclipse-temurin:21-jre-jammy
WORKDIR /app
COPY --from=build /build/target/*.jar /app/placeflow.jar
USER 10001:10001
ENTRYPOINT ["java","-XX:MaxRAMPercentage=60","-Duser.timezone=Asia/Kolkata","-jar","/app/placeflow.jar"]

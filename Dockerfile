# Etapa 1: build com Maven
FROM maven:3.9.16-eclipse-temurin-21-noble AS build
WORKDIR /src
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B package -Dmaven.test.skip=true

# Etapa 2: runtime só com JRE e usuário sem privilégios
FROM eclipse-temurin:21.0.13.1_2-jre-noble
RUN useradd --system --uid 10001 --no-create-home --shell /usr/sbin/nologin movieflix
WORKDIR /app
COPY --from=build /src/target/movieflix-*.jar app.jar
USER 10001
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]

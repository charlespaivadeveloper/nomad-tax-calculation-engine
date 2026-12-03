FROM maven:3.9-eclipse-temurin-21-alpine AS build
WORKDIR /workspace

# cache dependency resolution separately from source
COPY pom.xml .
COPY backend/tax-domain/pom.xml backend/tax-domain/pom.xml
COPY backend/tax-usecases/pom.xml backend/tax-usecases/pom.xml
COPY backend/tax-interface-adapters/pom.xml backend/tax-interface-adapters/pom.xml
COPY backend/tax-frameworks/pom.xml backend/tax-frameworks/pom.xml
RUN mvn dependency:go-offline -q

COPY backend/ backend/
RUN mvn package -DskipTests -pl backend/tax-frameworks -am

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=build /workspace/backend/tax-frameworks/target/tax-frameworks-*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]

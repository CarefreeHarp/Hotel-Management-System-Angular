# Compila el proyecto sin ejecutar las pruebas, que se verifican por separado.
FROM eclipse-temurin:17-jdk AS build
WORKDIR /app
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
COPY src/ src/
RUN chmod +x mvnw && ./mvnw -B -DskipTests package

# La imagen final solo necesita Java y el archivo ejecutable generado por Maven.
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /app/target/atlan-suites-backend-0.0.1-SNAPSHOT.jar app.jar

# Render proporciona PORT. En otros entornos se conserva el puerto local habitual.
CMD ["sh", "-c", "export SERVER_PORT=${PORT:-${SERVER_PORT:-8080}}; exec java -jar app.jar"]

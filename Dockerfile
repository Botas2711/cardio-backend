# Etapa 1: Compilación de la aplicación con Gradle y JDK 17
FROM eclipse-temurin:17-jdk-alpine AS builder
WORKDIR /app

# Instalar utilidades y preparar gradlew para entornos Linux (evita errores de CRLF Windows)
COPY gradlew .
COPY gradle gradle
COPY build.gradle settings.gradle ./
RUN touch gradle.properties
RUN sed -i 's/\r$//' gradlew && chmod +x gradlew
RUN ./gradlew dependencies --no-daemon || true

# Copiar el código fuente y compilar el JAR ejecutable
COPY src src
RUN ./gradlew bootJar --no-daemon -x test

# Etapa 2: Imagen liviana de ejecución
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app

COPY --from=builder /app/build/libs/*.jar app.jar

# Puerto inyectado por Railway
ENV PORT=8080
EXPOSE 8080

ENTRYPOINT ["sh", "-c", "java -Dserver.port=${PORT:-8080} -Djava.security.egd=file:/dev/./urandom -jar app.jar"]

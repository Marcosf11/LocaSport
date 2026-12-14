# Etapa 1: compilar o backend com Java 21 e Maven
FROM maven:3.9-eclipse-temurin-21 AS build

WORKDIR /app

COPY pom.xml ./
COPY src ./src

# Compila e empacota sem executar os testes automatizados
RUN mvn -B -DskipTests package

# Etapa 2: imagem menor para executar a aplicação
FROM eclipse-temurin:21-jre

ARG LOCASPORT_IMAGE_REVISION
ENV LOCASPORT_IMAGE_REVISION=${LOCASPORT_IMAGE_REVISION}

WORKDIR /app

RUN groupadd --system spring && useradd --system --gid spring --create-home spring

COPY --from=build /app/target/*.jar /app/app.jar

USER spring

EXPOSE 8080

# Plataformas de nuvem podem fornecer PORT; localmente usamos 8080.
ENTRYPOINT ["sh", "-c", "exec java -XX:MaxRAMPercentage=75.0 -Dserver.port=${PORT:-8080} -jar /app/app.jar"]

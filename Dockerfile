# Uma imagem por servico: o estagio de compilacao e identico para todos e fica em cache;
# so o estagio final muda conforme o MODULO e o JAR.
FROM maven:3.9-eclipse-temurin-17 AS compilacao
WORKDIR /fonte
COPY . .
RUN mvn -q -B -DskipTests package

FROM eclipse-temurin:17-jre
ENV TZ=America/Sao_Paulo
ARG JAR
WORKDIR /app
COPY --from=compilacao /fonte/${JAR} app.jar
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

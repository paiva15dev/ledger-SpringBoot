# syntax=docker/dockerfile:1

# ---------- Estágio 1: build ----------
# Imagem com JDK completo, usada só para compilar. Ela não vai para a imagem final.
FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace

# Copia primeiro só o que define as dependências. Enquanto pom.xml não mudar,
# o Docker reaproveita esta camada e não baixa tudo de novo a cada build.
COPY mvnw pom.xml ./
COPY .mvn .mvn
# O wrapper baixa o Maven na primeira execução, e esse download às vezes falha
# por instabilidade de rede. "--version" só faz o download; tentamos até 3 vezes.
RUN chmod +x mvnw \
    && (./mvnw -B -q --version || (sleep 10 && ./mvnw -B -q --version) || (sleep 30 && ./mvnw -B -q --version)) \
    && ./mvnw -B -q dependency:go-offline

# Agora o código. Os testes rodam no CI (precisam de Docker para o Testcontainers).
COPY src src
RUN ./mvnw -B -q -DskipTests package \
    && cp target/ledger-*.jar app.jar \
    && java -Djarmode=tools -jar app.jar extract --layers --launcher --destination extracted

# ---------- Estágio 2: runtime ----------
# Só o JRE: imagem menor e com menos coisa que possa ser explorada.
FROM eclipse-temurin:21-jre
WORKDIR /app

# Nunca rodar a aplicação como root dentro do container.
RUN useradd --system --uid 1001 ledger
USER ledger

# Camadas da mais estável para a que mais muda: num build novo,
# normalmente só a camada "application" (o seu código) é trocada.
COPY --from=build /workspace/extracted/dependencies/ ./
COPY --from=build /workspace/extracted/spring-boot-loader/ ./
COPY --from=build /workspace/extracted/snapshot-dependencies/ ./
COPY --from=build /workspace/extracted/application/ ./

EXPOSE 8081
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]

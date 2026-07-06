# --- Build stage ---
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build

# Trust corporate TLS-interception CAs (e.g. Zscaler) so Maven can reach Maven Central.
# Drop any extra roots as .pem files into certs/ — harmless if the directory is empty.
COPY certs/ /tmp/certs/
RUN if ls /tmp/certs/*.pem >/dev/null 2>&1; then \
      cd /tmp/certs && \
      for f in *.pem; do \
        awk -v out="$f" '/BEGIN CERT/{n++} n{print > (out "." n ".crt")}' "$f"; \
      done && \
      for c in *.crt; do \
        keytool -importcert -noprompt -cacerts -storepass changeit -alias "corp-$c" -file "$c"; \
      done; \
    fi

COPY maven-settings.xml pom.xml ./
RUN --mount=type=cache,target=/root/.m2 mvn -s maven-settings.xml -q -B dependency:go-offline
COPY src ./src
RUN --mount=type=cache,target=/root/.m2 mvn -s maven-settings.xml -q -B package -DskipTests

# --- Runtime stage ---
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /build/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]

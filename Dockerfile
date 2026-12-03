FROM eclipse-temurin:21-jdk-jammy

WORKDIR /app
COPY . /app

RUN mkdir -p /app/backend/lib /app/backend/out /app/backend/data \
 && curl -sSL -o /app/backend/lib/sqlite-jdbc-3.47.2.0.jar https://repo1.maven.org/maven2/org/xerial/sqlite-jdbc/3.47.2.0/sqlite-jdbc-3.47.2.0.jar \
 && curl -sSL -o /app/backend/lib/slf4j-api-2.0.16.jar https://repo1.maven.org/maven2/org/slf4j/slf4j-api/2.0.16/slf4j-api-2.0.16.jar \
 && curl -sSL -o /app/backend/lib/slf4j-nop-2.0.16.jar https://repo1.maven.org/maven2/org/slf4j/slf4j-nop/2.0.16/slf4j-nop-2.0.16.jar \
 && curl -sSL -o /app/backend/lib/json-20240303.jar https://repo1.maven.org/maven2/org/json/json/20240303/json-20240303.jar \
 && find /app/backend/src/main/java -name "*.java" -print0 | xargs -0 javac -cp "/app/backend/lib/*" -d /app/backend/out

WORKDIR /app/backend
EXPOSE 8080

CMD ["java", "-cp", "out:lib/*", "com.parcelx.Main"]

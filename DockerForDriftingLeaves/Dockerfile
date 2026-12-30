FROM eclipse-temurin:21-jre-alpine

WORKDIR /app
RUN addgroup -S app && adduser -S -G app app \
    && mkdir /app/logs && chown app:app /app/logs

COPY backend/DriftingLeaves-server.jar app.jar
USER app
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]

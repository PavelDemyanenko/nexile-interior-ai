# Dockerfile
FROM amazoncorretto:25-alpine

WORKDIR /app

COPY designgen-api/target/designgen-api-*.jar /app/app.jar

RUN mkdir -p /models && \
    addgroup -S appgroup && adduser -S appuser -G appgroup

USER appuser

EXPOSE 8080

ENV JAVA_OPTS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0"

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/app.jar"]
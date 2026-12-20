FROM eclipse-temurin:21-jre-alpine AS runtime

WORKDIR /app
RUN addgroup -S resqnet && adduser -S resqnet -G resqnet

COPY target/resqnet-backend-2.0.0.jar /app/resqnet-backend.jar
RUN mkdir -p /app/data && chown -R resqnet:resqnet /app

USER resqnet
EXPOSE 8080

ENV PORT=8080 \
    JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -XX:+UseG1GC"

HEALTHCHECK --interval=30s --timeout=5s --start-period=25s --retries=3 \
  CMD wget -qO- http://127.0.0.1:${PORT}/actuator/health || exit 1

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/resqnet-backend.jar"]

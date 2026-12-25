FROM eclipse-temurin:25-jre-noble

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl fontconfig fonts-dejavu-core \
    && rm -rf /var/lib/apt/lists/* \
    && install -d -o 10002 -g 10001 -m 0750 /run/peel-worker

WORKDIR /app
COPY peelserver-*.jar /app/peelserver.jar
USER 10001:10001
ENTRYPOINT ["java", "-jar", "/app/peelserver.jar"]

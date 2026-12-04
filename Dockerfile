FROM alpine:edge AS java17

WORKDIR /app
RUN apk upgrade --no-cache && \
    apk add --no-cache --repository=https://dl-cdn.alpinelinux.org/alpine/edge/community openjdk17=17.0.21.1_p2-r0 && \
    apk add --no-cache libstdc++~=15.2 glib~=2.90 krb5~=1.22 pcre~=8.45 bash~=5.3
ENV JAVA_HOME=/usr/lib/jvm/java-17-openjdk
RUN wget "https://sca-downloads.s3.amazonaws.com/cli/latest/ScaResolver-musl64.tar.gz" -O "ScaResolver.tar.gz" && tar -xvzf ScaResolver.tar.gz && mv ScaResolver Configuration.yml /app && rm ScaResolver.tar.gz && \
    sed -i 's|^LogsDirectory:.*|LogsDirectory: /tmp/scaresolver-logs|' /app/Configuration.yml && \
    adduser -D -u 10001 cxflow && \
    chown cxflow:cxflow /app
COPY build/libs/*.jar cx-flow.jar
USER 10001
HEALTHCHECK --interval=30s --timeout=5s --start-period=90s --retries=3 CMD wget -q -O /dev/null "http://localhost:${PORT:-8585}/actuator/health" || exit 1
ENTRYPOINT ["java", "-Xms512m", "-Xmx2048m", "-Djava.security.egd=file:/dev/./urandom", "-Dspring.profiles.active=web", "-jar", "cx-flow.jar"]
EXPOSE 8080

FROM debian:11 AS java17-debian

WORKDIR /app

# Runtime deps from the debian base.
RUN apt-get update && \
    apt-get install -y --no-install-recommends ca-certificates=20250419~deb12u1~deb11u1 libgssapi-krb5-2=1.18.3-6+deb11u8 wget=1.21-1+deb11u2 && \
    rm -rf /var/lib/apt/lists/*

RUN wget -O /tmp/jre17.tar.gz "https://api.adoptium.net/v3/binary/latest/17/ga/linux/x64/jre/hotspot/normal/eclipse" && \
    mkdir -p /opt/java && \
    tar -xzf /tmp/jre17.tar.gz -C /opt/java && \
    mv /opt/java/jdk-* /opt/java/openjdk && \
    rm /tmp/jre17.tar.gz
ENV JAVA_HOME=/opt/java/openjdk
ENV PATH=$JAVA_HOME/bin:$PATH

RUN wget https://sca-downloads.s3.amazonaws.com/cli/latest/ScaResolver-linux64.tar.gz -O "ScaResolver.tar.gz" && tar -xvzf ScaResolver.tar.gz && rm ScaResolver.tar.gz && \
    sed -i 's|^LogsDirectory:.*|LogsDirectory: /tmp/scaresolver-logs|' /app/Configuration.yml && \
    useradd --system --uid 10001 --home-dir /app --shell /usr/sbin/nologin cxflow && \
    chown cxflow:cxflow /app
COPY build/libs/*.jar cx-flow.jar
USER 10001
HEALTHCHECK --interval=30s --timeout=5s --start-period=90s --retries=3 CMD wget -q -O /dev/null "http://localhost:${PORT:-8585}/actuator/health" || exit 1
ENTRYPOINT ["java", "-Xms512m", "-Xmx2048m", "-Djava.security.egd=file:/dev/./urandom", "-Dspring.profiles.active=web", "-jar", "cx-flow.jar"]
EXPOSE 8080

FROM alpine:3.21.7 AS cxgo8

WORKDIR /app
RUN apk upgrade --no-cache && \
    apk add --no-cache --repository=https://dl-cdn.alpinelinux.org/alpine/edge/community openjdk8=8.302.08-r2 && \
    apk add --no-cache libstdc++=14.2.0-r4 glib=2.82.5-r0 krb5=1.21.3-r0 pcre=8.45-r3 bash=5.2.37-r0
ENV JAVA_HOME=/usr/lib/jvm/java-1.8-openjdk
RUN wget "https://sca-downloads.s3.amazonaws.com/cli/latest/ScaResolver-musl64.tar.gz" -O "ScaResolver.tar.gz" && tar -xvzf ScaResolver.tar.gz && mv ScaResolver Configuration.yml /app && rm ScaResolver.tar.gz && \
    sed -i 's|^LogsDirectory:.*|LogsDirectory: /tmp/scaresolver-logs|' /app/Configuration.yml && \
    adduser -D -u 10001 cxflow && \
    chown cxflow:cxflow /app
COPY build/libs/cxgo/*.jar cx-flow.jar
USER 10001
HEALTHCHECK --interval=30s --timeout=5s --start-period=90s --retries=3 CMD wget -q -O /dev/null "http://localhost:${PORT:-8080}/actuator/health" || exit 1
ENTRYPOINT ["java", "-Xms512m", "-Xmx2048m", "-Djava.security.egd=file:/dev/./urandom", "-Dspring.profiles.active=cxgo", "-jar", "cx-flow.jar"]
EXPOSE 8080

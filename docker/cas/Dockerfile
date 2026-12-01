FROM apereo/cas:v6.2.4 AS cas-base

FROM maven:3.9.9-eclipse-temurin-21 AS build
COPY --from=cas-base /cas-overlay/cas.war /cas-overlay/cas.war
COPY docker/cas/ui /cas-ui
RUN mvn -B -q org.apache.maven.plugins:maven-dependency-plugin:3.7.0:copy \
        -Dartifact=org.apereo.cas:cas-server-support-json-service-registry:6.2.4 \
        -DoutputDirectory=/tmp/WEB-INF/lib \
    && mvn -B -q org.apache.maven.plugins:maven-dependency-plugin:3.7.0:copy \
        -Dartifact=org.apereo.cas:cas-server-support-jdbc:6.2.4 \
        -DoutputDirectory=/tmp/WEB-INF/lib \
    && mvn -B -q org.apache.maven.plugins:maven-dependency-plugin:3.7.0:copy \
        -Dartifact=org.apereo.cas:cas-server-support-jdbc-authentication:6.2.4 \
        -DoutputDirectory=/tmp/WEB-INF/lib \
    && mvn -B -q org.apache.maven.plugins:maven-dependency-plugin:3.7.0:copy \
        -Dartifact=org.apereo.cas:cas-server-support-jpa-util:6.2.4 \
        -DoutputDirectory=/tmp/WEB-INF/lib \
    && mvn -B -q org.apache.maven.plugins:maven-dependency-plugin:3.7.0:copy \
        -Dartifact=mysql:mysql-connector-java:8.0.20 \
        -DoutputDirectory=/tmp/WEB-INF/lib \
    && cd /tmp \
    && jar uf0 /cas-overlay/cas.war WEB-INF/lib \
    && jar uf0 /cas-overlay/cas.war -C /cas-ui .

FROM apereo/cas:v6.2.4
COPY --from=build /cas-overlay/cas.war /cas-overlay/cas.war

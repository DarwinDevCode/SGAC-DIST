# Imagen de un servicio. Se elige con el argumento MODULO: gateway, acceso, concurso, ayudantias o avisos.

# Todos los servicios se compilan una sola vez. Las pruebas se ejecutan aparte porque necesitan Docker
FROM eclipse-temurin:21-jdk-alpine AS compilacion
WORKDIR /codigo
COPY . .
RUN --mount=type=cache,target=/root/.m2 sed -i 's/\r$//' mvnw && sh mvnw -B -ntp -q -DskipTests package

FROM compilacion AS capas
ARG MODULO
RUN java -Djarmode=tools -jar "$MODULO/target/$MODULO.jar" extract --layers --launcher --destination /capas

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S sgac && adduser -S -G sgac sgac
WORKDIR /app
# Aquí se monta el volumen de archivos; así toma este dueño la primera vez
RUN mkdir /archivos && chown sgac:sgac /archivos
COPY --from=capas /capas/dependencies/ ./
COPY --from=capas /capas/spring-boot-loader/ ./
COPY --from=capas /capas/snapshot-dependencies/ ./
COPY --from=capas /capas/application/ ./
USER sgac
EXPOSE 8080
# Los nombres se resuelven de nuevo cada 3 s: así se dejan de usar pronto las instancias detenidas
ENV TZ=America/Guayaquil \
    JAVA_TOOL_OPTIONS="-XX:+UseSerialGC -XX:MaxRAMPercentage=60 -Dfile.encoding=UTF-8 -Dsun.net.inetaddr.ttl=3"
HEALTHCHECK --interval=10s --timeout=3s --start-period=90s --retries=6 \
  CMD wget -q -O /dev/null http://localhost:8080/actuator/health/readiness || exit 1
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]

# syntax=docker/dockerfile:1

# ---- Stage 1: build bằng Gradle wrapper trên JDK 21 ----
FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace

# Tải Gradle + dependency trước để tận dụng cache layer khi chỉ đổi mã nguồn
COPY gradlew settings.gradle.kts build.gradle.kts ./
COPY gradle gradle
RUN chmod +x gradlew \
    && ./gradlew --no-daemon dependencies > /dev/null

COPY src src
# Test chạy ở CI (./gradlew build), image chỉ đóng gói
RUN ./gradlew --no-daemon bootJar -x test \
    && JAR=$(find build/libs -name '*.jar' ! -name '*-plain.jar') \
    && java -Djarmode=tools -jar "$JAR" extract --layers --launcher --destination build/extracted

# ---- Stage 2: runtime chỉ có JRE 21 ----
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN addgroup -S vosor && adduser -S vosor -G vosor \
    && mkdir logs && chown vosor:vosor logs
USER vosor

# Tách layer: dependency ít thay đổi nằm dưới, mã ứng dụng nằm trên cùng
COPY --from=build /workspace/build/extracted/dependencies/ ./
COPY --from=build /workspace/build/extracted/spring-boot-loader/ ./
COPY --from=build /workspace/build/extracted/snapshot-dependencies/ ./
COPY --from=build /workspace/build/extracted/application/ ./

# JVM chạy theo UTC (xem ServerApplication); giới hạn heap theo bộ nhớ container
ENV TZ=UTC \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -Duser.timezone=UTC"

EXPOSE 8080
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]

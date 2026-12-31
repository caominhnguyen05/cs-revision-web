FROM eclipse-temurin:21-jdk AS build
WORKDIR /build
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN ./mvnw -B -q dependency:go-offline
COPY src src
# CI runs the tests, which need a database.
RUN ./mvnw -B -q package -DskipTests
RUN java -Djarmode=tools -jar target/backend.jar extract --destination app

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --no-create-home app
COPY --from=build /build/app ./
# Start the application once, without a database, and save the loaded classes.
# This shortens every later start. The URL only has to be valid, not reachable.
RUN SPRING_DATASOURCE_URL=jdbc:postgresql://127.0.0.1:1/none \
	java -XX:ArchiveClassesAtExit=backend.jsa -Dspring.context.exit=onRefresh -jar backend.jar
USER app
# Leaves room for memory outside the heap in a 512 MB container.
ENV JAVA_TOOL_OPTIONS="-XX:SharedArchiveFile=/app/backend.jsa -XX:MaxRAMPercentage=50 -XX:+ExitOnOutOfMemoryError"
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "backend.jar"]

# Stage 1: Build the Spring Boot application with Maven
FROM eclipse-temurin:25-jdk AS build
WORKDIR /app
COPY backend/ .
RUN mkdir -p .mvn/wrapper && \
    printf "wrapperVersion=3.3.4\ndistributionType=only-script\ndistributionUrl=https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/3.10.2/apache-maven-3.10.2-bin.zip\n" > .mvn/wrapper/maven-wrapper.properties && \
    sed -i 's/\r$//' mvnw && \
    chmod +x mvnw && \
    ./mvnw clean package -DskipTests

# Stage 2: Run the packaged JAR (with built-in cloud database fallback)
FROM eclipse-temurin:25-jre
WORKDIR /app
RUN mkdir -p /app/uploads /app/data
COPY backend/uploads/ /app/uploads/
COPY --from=build /app/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-Dspring.profiles.active=cloud", "-jar", "app.jar"]

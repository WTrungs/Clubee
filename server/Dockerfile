FROM eclipse-temurin:21-jdk AS dev
WORKDIR /app

COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -B -q dependency:go-offline

COPY src ./src
EXPOSE 8080
CMD ["./mvnw", "-B", "spring-boot:run"]

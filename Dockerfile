FROM maven:3.9.9-eclipse-temurin-21

WORKDIR /app

# Cache Maven dependencies between builds
COPY pom.xml .
RUN mvn -B dependency:go-offline

COPY src ./src

EXPOSE 8080

CMD ["mvn", "spring-boot:run"]

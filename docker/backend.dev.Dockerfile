FROM mirror.gcr.io/library/gradle:jdk25-alpine

WORKDIR /home/gradle/project

ENV GRADLE_USER_HOME=/home/gradle/.gradle

EXPOSE 8080

CMD ["./gradlew", "run", "--no-daemon", "-x", "test"]

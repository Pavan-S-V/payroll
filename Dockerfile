FROM eclipse-temurin:17-jdk
WORKDIR /app
COPY Main.java .
COPY public ./public
RUN javac -encoding UTF-8 Main.java
ENV JAVA_TOOL_OPTIONS="-Dfile.encoding=UTF-8"
CMD ["java", "Main"]

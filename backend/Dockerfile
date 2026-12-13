FROM eclipse-temurin:8-jre-jammy
WORKDIR /app
COPY library.jar driver.jar index.html ./
ENV BIND_ADDRESS=0.0.0.0 PORT=8081
EXPOSE 8081
ENTRYPOINT ["java","-cp","library.jar:driver.jar","LibraryServer"]


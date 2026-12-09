# pull already provided base image java 21 runtime to run the application instead of installing java 21 runtime.
FROM eclipse-temurin:21-jre

# Crete (if not present) '/app' directory and set as working directory for subsequent commands.
WORKDIR /app

# Copy the jar file from the target directory of the host machine to the working directory of the container and rename this copied to 'sde.jar'
COPY target/spring-boot1-0.0.1-SNAPSHOT.jar sde.jar

# Create a user 'appuser'
RUN useradd --system --no-create-home --shell /usr/sbin/nologin appuser

# From this point onwards, all commands will be executed as 'appuser' instead of root user.
# when docker build will finish then image metadata will have 'appuser' as default user so that when a container from this image will be run
# it will run the entrypoint command as 'appuser' under his previledge instead of root user.
USER appuser

# Its a metadata to inform docker that inside the container, this application will listen on 8080. This is not to expose or open the port to outside
EXPOSE 8080

# whenever a container from this image is run/started, this command will be executed to start the application. Essesially it is "java -jar sde.jar"
ENTRYPOINT ["java", "-jar", "sde.jar"]
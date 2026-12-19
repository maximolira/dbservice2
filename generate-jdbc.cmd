set "JAVA_HOME=C:\Program Files\Java\jdk-22"
set "PATH=%JAVA_HOME%\bin;%PATH%"
mvnw.cmd package dependency:copy-dependencies -DskipTests -DincludeScope=runtime -DoutputDirectory=target/driver-libs
copy target\jdbcservice2-0.0.1-SNAPSHOT.jar.original target\driver-libs\jdbcservice2-driver.jar
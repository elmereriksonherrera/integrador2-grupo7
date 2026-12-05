# Contenedor de respaldo automatizado: mysqldump + gzip + cifrado AES-256 + retención.
FROM mysql:8.0
RUN microdnf install -y openssl gzip findutils && microdnf clean all
COPY respaldo.sh /usr/local/bin/respaldo.sh
COPY bucle.sh /usr/local/bin/bucle.sh
COPY restaurar.sh /usr/local/bin/restaurar.sh
RUN chmod +x /usr/local/bin/respaldo.sh /usr/local/bin/bucle.sh /usr/local/bin/restaurar.sh
ENTRYPOINT ["/usr/local/bin/bucle.sh"]

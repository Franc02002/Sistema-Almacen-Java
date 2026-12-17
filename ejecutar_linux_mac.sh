#!/usr/bin/env bash
DIR="$( cd "$( dirname "${BASH_SOURCE[0]}" )" >/dev/null 2>&1 && pwd )"
cd "$DIR"
if command -v mvn >/dev/null 2>&1; then
    mvn compile exec:java -Dexec.mainClass="almacen.Principal"
elif [ -f "$DIR/target/classes/almacen/Principal.class" ]; then
    java -cp "$DIR/target/classes:$DIR/lib/*" almacen.Principal "$@"
else
    echo "Importe el proyecto Maven en su IDE (Java 21) y ejecute almacen.Principal"
fi

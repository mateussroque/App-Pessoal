#!/bin/bash
# Acompanha o app durante os testes. Se ele passar 20 s com a CPU no máximo, ou se o
# teste ficar 45 s sem avançar, registra o que o app e o SpringBoard estavam fazendo.
LOG=$1; OUT=$2; BUSY=0; SAVED=0
mkdir -p "$OUT"
limited() { perl -e 'alarm 60; exec @ARGV' "$@" > /dev/null 2>&1; } # o "sample" às vezes não volta
while sleep 5; do
  PID=$(pgrep -f "/Rotina\.app/Rotina( |$)" | tail -1) # o teste abre o app com parâmetros
  CPU=$([[ -n "$PID" ]] && ps -o pcpu= -p "$PID" | tr -d ' ')
  STILL=$(( $(date +%s) - $(stat -f %m "$LOG" 2>/dev/null || date +%s) ))
  echo "$(date +%T) app=${PID:--} cpu=${CPU:--} parado=${STILL}s carga=$(sysctl -n vm.loadavg) $(ps -Aro pcpu=,comm= | awk 'NR<4' | sed 's|/.*/||' | tr '\n' ';')" >> "$OUT/cpu.txt"
  if [[ -n "$CPU" && ${CPU%.*} -ge 80 ]]; then BUSY=$((BUSY + 1)); else BUSY=0; fi
  if [[ $SAVED -lt 6 && -n "$PID" ]] && [[ $BUSY -ge 4 || $STILL -ge 45 ]]; then
    SAVED=$((SAVED + 1)); BUSY=0
    N="$(date +%H%M%S)-cpu${CPU%.*}-parado${STILL}"
    limited sample "$PID" 3 -mayDie -file "$OUT/app-$N.txt"
    limited sample SpringBoard 2 -mayDie -file "$OUT/springboard-$N.txt"
    ps -Aro pcpu,comm | awk 'NR<9' > "$OUT/processos-$N.txt"
    sleep 20
  fi
done

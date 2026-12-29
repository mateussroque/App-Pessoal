#!/bin/bash
# O simulador recém-ligado passa minutos se preparando e deixa a máquina lenta a ponto de
# travar os testes. Espera a carga baixar, por no máximo 12 minutos.
for _ in $(seq 72); do
  LOAD=$(sysctl -n vm.loadavg | awk '{print int($2)}')
  [[ $LOAD -lt 12 ]] && break
  sleep 10
done
echo "Carga ao começar: $(sysctl -n vm.loadavg)"

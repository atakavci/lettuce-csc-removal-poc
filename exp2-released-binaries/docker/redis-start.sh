#!/bin/sh
# Starts every Redis endpoint of the experiment inside one container, so that all nodes can announce
# 127.0.0.1 and be reached from the host through 1:1 published ports.
#   6390  standalone master        6391  replica of 6390      26390  sentinel watching 6390 as "mymaster"
#   6392  password + ACL user      7390-7392  cluster masters  7393   cluster replica of 7390
set -e
cd /data
mkdir -p m r a s c0 c1 c2 c3
common="--save '' --appendonly no --protected-mode no --bind 0.0.0.0"
wait_for() { until redis-cli -p "$1" $2 ping >/dev/null 2>&1; do sleep 0.2; done; }

eval redis-server --port 6390 --dir /data/m $common &
wait_for 6390
eval redis-server --port 6391 --dir /data/r --replicaof 127.0.0.1 6390 --replica-announce-ip 127.0.0.1 $common &
eval redis-server --port 6392 --dir /data/a --requirepass foobared $common &
wait_for 6391; wait_for 6392 "-a foobared --no-auth-warning"
redis-cli -p 6392 -a foobared --no-auth-warning ACL SETUSER spring on '>data' '~*' '&*' '+@all' >/dev/null

cat > /data/s/sentinel.conf <<CONF
port 26390
bind 0.0.0.0
protected-mode no
sentinel announce-ip 127.0.0.1
sentinel monitor mymaster 127.0.0.1 6390 1
sentinel down-after-milliseconds mymaster 5000
CONF
redis-sentinel /data/s/sentinel.conf &

i=0
for p in 7390 7391 7392 7393; do
  eval redis-server --port $p --dir /data/c$i --cluster-enabled yes --cluster-config-file nodes.conf \
    --cluster-node-timeout 5000 --cluster-announce-ip 127.0.0.1 $common &
  i=$((i+1))
done
for p in 7390 7391 7392 7393 26390; do wait_for $p; done
redis-cli --cluster create 127.0.0.1:7390 127.0.0.1:7391 127.0.0.1:7392 --cluster-replicas 0 --cluster-yes >/dev/null
sleep 2
redis-cli --cluster add-node 127.0.0.1:7393 127.0.0.1:7390 --cluster-slave >/dev/null
until [ "$(redis-cli -p 7390 cluster info | tr -d '\r' | sed -n 's/^cluster_state://p')" = ok ] \
   && [ "$(redis-cli -p 7390 cluster info | tr -d '\r' | sed -n 's/^cluster_known_nodes://p')" = 4 ] \
   && [ "$(redis-cli -p 7393 info replication | tr -d '\r' | sed -n 's/^master_link_status://p')" = up ] \
   && [ "$(redis-cli -p 6390 info replication | tr -d '\r' | sed -n 's/^connected_slaves://p')" = 1 ]; do sleep 0.5; done
touch /data/ready
wait

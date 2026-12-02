#!/bin/bash
set -euo pipefail
# Work only inside the worker's PRIVATE cgroup namespace. Keep all sandboxes
# under the container limits; never mount or change the host cgroup hierarchy.
test -f /sys/fs/cgroup/cgroup.controllers
mkdir -p /sys/fs/cgroup/services /sys/fs/cgroup/sandboxes
while read -r pid; do
    echo "$pid" > /sys/fs/cgroup/services/cgroup.procs
done < /sys/fs/cgroup/cgroup.procs
echo '+cpu +memory +pids' > /sys/fs/cgroup/cgroup.subtree_control
echo '+cpu +memory +pids' > /sys/fs/cgroup/sandboxes/cgroup.subtree_control
exec runuser --preserve-environment -u judge0 -- /bin/bash /secure-entrypoint.sh "$@"

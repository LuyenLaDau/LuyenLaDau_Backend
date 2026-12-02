FROM judge0/judge0:1.13.1
USER root
# Judge0's Debian headers predate quotactl_fd (x86_64 syscall 443).
ADD https://github.com/ioi/isolate/archive/refs/tags/v2.2.tar.gz /tmp/isolate.tar.gz
RUN echo '622399c6d88f050cb025bb8c8c0c8e5d69762777f8f64478c0c1fc2c7a71730f  /tmp/isolate.tar.gz' | sha256sum -c - \
    && tar -xzf /tmp/isolate.tar.gz -C /tmp \
    && test "$(uname -m)" = x86_64 \
    && make -C /tmp/isolate-2.2 isolate CFLAGS_EXTRA=-DSYS_quotactl_fd=443 SYSTEMD_CFLAGS= SYSTEMD_LIBS= \
    && install -m 4755 /tmp/isolate-2.2/isolate /usr/local/bin/isolate \
    && rm -rf /tmp/isolate-2.2 /tmp/isolate.tar.gz
# Isolate 2 always accounts CPU across the cgroup; the old switches were removed.
RUN sed -i 's/--no-cg-timing//g; s/--cg-timing//g' /api/app/jobs/isolate_job.rb
COPY isolate.conf /usr/local/etc/isolate
COPY entrypoint.sh /cgroup2-entrypoint.sh
RUN chmod 755 /cgroup2-entrypoint.sh

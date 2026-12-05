
#define _GNU_SOURCE

#include <errno.h>
#include <linux/limits.h>
#include <unistd.h>
#include <stdio.h>
#include <fcntl.h>
#include <stdlib.h>
#include <sched.h>
#include <string.h>

#define FREQ_MAX 256

void bigcore_format_cpu_path(char *buffer, unsigned int cpu_core) {
    if (buffer == NULL) {
        return;
    }

    snprintf(
        buffer,
        PATH_MAX,
        "/sys/devices/system/cpu/cpu%u/cpufreq/cpuinfo_max_freq",
        cpu_core
    );
}

/*
 * Default: biarkan Android menguruskan penjadualan CPU.
 * Penggunaan big core hanya diaktifkan secara manual.
 */
void bigcore_set_affinity(void) {
    const char *force = getenv("VEXORA_FORCE_BIG_CORE");

    if (force == NULL || strcmp(force, "1") != 0) {
        printf("bigcore: default scheduler enabled\n");
        return;
    }

    char path[PATH_MAX];
    char buffer[FREQ_MAX + 1];

    unsigned long max_freq = 0;
    unsigned int big_core_id = 0;

    long count = sysconf(_SC_NPROCESSORS_CONF);

    if (count <= 0) {
        printf("bigcore: cannot detect CPU count\n");
        return;
    }

    if (count > CPU_SETSIZE) {
        count = CPU_SETSIZE;
    }

    for (unsigned int core = 0; core < (unsigned int) count; core++) {
        bigcore_format_cpu_path(path, core);

        int fd = open(path, O_RDONLY | O_CLOEXEC);

        if (fd < 0) {
            continue;
        }

        ssize_t bytes = read(fd, buffer, FREQ_MAX);
        close(fd);

        if (bytes <= 0) {
            continue;
        }

        buffer[bytes] = '\0';

        char *end = NULL;
        errno = 0;

        unsigned long frequency = strtoul(buffer, &end, 10);

        if (errno == 0 &&
            end != buffer &&
            frequency > max_freq) {
            max_freq = frequency;
            big_core_id = core;
        }
    }

    if (max_freq == 0) {
        printf("bigcore: frequency unavailable\n");
        return;
    }

    cpu_set_t set;
    CPU_ZERO(&set);
    CPU_SET(big_core_id, &set);

    if (sched_setaffinity(0, sizeof(set), &set) != 0) {
        printf(
            "bigcore: affinity failed: %s\n",
            strerror(errno)
        );
        return;
    }

    printf(
        "bigcore: CPU %u selected (%lu Hz)\n",
        big_core_id,
        max_freq
    );
}

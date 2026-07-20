package com.caffeine.nabiz.scheduler;

import com.caffeine.nabiz.store.ReportJobStore;
import com.caffeine.nabiz.scheduler.worker.ReportJobWorker;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.ExecutorService;

@Component
public class ReportJobScheduler {

    private static final Logger log = LoggerFactory.getLogger(ReportJobScheduler.class);

    private final ReportJobStore jobStore;
    private final ReportJobWorker jobWorker;
    private final ExecutorService executor;

    public ReportJobScheduler(ReportJobStore jobStore,
                              ReportJobWorker jobWorker,
                              ExecutorService reportVirtualThreadExecutor) {
        this.jobStore = jobStore;
        this.jobWorker = jobWorker;
        this.executor = reportVirtualThreadExecutor;
    }

    @Scheduled(fixedDelayString = "${nabiz.reporting.dispatcher-delay:PT1S}")
    public void dispatchPendingReport() {
        jobStore.claimNextPending().ifPresent(claim ->
                executor.submit(() -> jobWorker.run(claim)));
    }

    @Scheduled(fixedDelayString = "${nabiz.reporting.reaper-delay:PT10S}")
    @SchedulerLock(name = "requeue-stale-report-jobs")
    public void requeueStaleReports() {
        int requeued = jobStore.requeueStaleJobs();
        if (requeued > 0) {
            log.warn("Requeued {} stale F7 report job(s)", requeued);
        }
    }
}

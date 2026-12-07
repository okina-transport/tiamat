package org.rutebanken.tiamat.exporter;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.rutebanken.tiamat.model.job.Job;
import org.rutebanken.tiamat.model.job.JobStatus;
import org.rutebanken.tiamat.repository.JobRepository;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

public class PostProcessStatusListenerTest {

    private JobRepository jobRepository;

    private PostProcessStatusListener listener;

    private Job job;

    @BeforeEach
    public void setUp() {
        jobRepository = mock(JobRepository.class);
        listener = new PostProcessStatusListener(jobRepository);
        job = new Job();
        job.setId(613L);
        job.setStatus(JobStatus.FINISHED);
        job.setLugCompleted(false);
        when(jobRepository.findById(613L)).thenReturn(Optional.of(job));
    }

    @Test
    public void completedPostProcessMarksJobAsLugCompleted() {
        listener.processMessage("{\"jobId\":613,\"status\":\"COMPLETED\"}");

        assertTrue(job.getLugCompleted());
        assertEquals(JobStatus.FINISHED, job.getStatus());
        verify(jobRepository).save(job);
    }

    @Test
    public void failedPostProcessSetsJobAsFailedWithMessage() {
        listener.processMessage("{\"jobId\":613,\"status\":\"FAILED\",\"errorMessage\":\"Le service de post-traitement est indisponible\"}");

        assertEquals(JobStatus.FAILED, job.getStatus());
        assertEquals("Le service de post-traitement est indisponible", job.getMessage());
        verify(jobRepository).save(job);
    }

    @Test
    public void unknownPropertyIsIgnored() {
        listener.processMessage("{\"jobId\":613,\"status\":\"COMPLETED\",\"timestamp\":\"2026-12-14T10:00:00Z\"}");

        assertTrue(job.getLugCompleted());
        verify(jobRepository).save(job);
    }

    @Test
    public void missingStatusDoesNotCompleteJob() {
        listener.processMessage("{\"jobId\":613}");

        assertFalse(job.getLugCompleted());
        assertEquals(JobStatus.FINISHED, job.getStatus());
        verify(jobRepository, never()).save(any());
    }

    @Test
    public void unknownStatusDoesNotCompleteJob() {
        listener.processMessage("{\"jobId\":613,\"status\":\"ERROR\"}");

        assertFalse(job.getLugCompleted());
        assertEquals(JobStatus.FINISHED, job.getStatus());
        verify(jobRepository, never()).save(any());
    }

    @Test
    public void unknownJobIsIgnored() {
        when(jobRepository.findById(1L)).thenReturn(Optional.empty());

        listener.processMessage("{\"jobId\":1,\"status\":\"COMPLETED\"}");

        verify(jobRepository, never()).save(any());
    }

    @Test
    public void invalidMessageIsIgnored() {
        listener.processMessage("not a json message");

        verify(jobRepository, never()).save(any());
    }
}

package org.rutebanken.tiamat.exporter;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.rutebanken.tiamat.model.job.Job;
import org.rutebanken.tiamat.model.job.JobStatus;
import org.rutebanken.tiamat.repository.JobRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jms.annotation.JmsListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Updates an export job with the result of its post process (LUG), sent by marduk.
 */
@Component
public class PostProcessStatusListener {

    private static final Logger logger = LoggerFactory.getLogger(PostProcessStatusListener.class);

    private static final ObjectMapper objectMapper = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
            .configure(DeserializationFeature.READ_UNKNOWN_ENUM_VALUES_AS_NULL, true);

    private final JobRepository jobRepository;

    public PostProcessStatusListener(JobRepository jobRepository) {
        this.jobRepository = jobRepository;
    }

    @JmsListener(destination = "${post.process.status.queue.name:TiamatPostProcessStatusQueue}")
    @Transactional
    public void processMessage(String content) {
        PostProcessStatusMessage message;
        try {
            message = objectMapper.readValue(content, PostProcessStatusMessage.class);
        } catch (JsonProcessingException e) {
            logger.error("Invalid post process status message : {}", content, e);
            return;
        }

        Optional<Job> existingJobOpt = message.jobId() == null ? Optional.empty() : jobRepository.findById(message.jobId());
        if (existingJobOpt.isEmpty()) {
            logger.error("Unable to update the post process status of job {} : job not found", message.jobId());
            return;
        }

        Job job = existingJobOpt.get();
        switch (message.status()) {
            case FAILED -> {
                job.setStatus(JobStatus.FAILED);
                job.setMessage(message.errorMessage());
            }
            case COMPLETED -> job.setLugCompleted(true);
            case null -> {
                logger.error("Missing or unknown post process status for job {} : {}", job.getId(), content);
                return;
            }
        }
        jobRepository.save(job);
        logger.info("Post process status {} saved for job {}", message.status(), job.getId());
    }
}

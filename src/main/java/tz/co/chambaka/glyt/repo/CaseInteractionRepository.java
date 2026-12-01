package tz.co.chambaka.glyt.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import tz.co.chambaka.glyt.domain.CaseInteraction;

import java.util.List;

public interface CaseInteractionRepository extends JpaRepository<CaseInteraction, Long> {
    List<CaseInteraction> findBySupportCaseIdOrderByCreatedAtDesc(Long caseId);
}

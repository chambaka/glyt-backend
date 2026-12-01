package tz.co.chambaka.glyt.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import tz.co.chambaka.glyt.domain.CaseBag;

import java.util.List;

public interface CaseBagRepository extends JpaRepository<CaseBag, Long> {
    List<CaseBag> findBySupportCaseId(Long caseId);
}

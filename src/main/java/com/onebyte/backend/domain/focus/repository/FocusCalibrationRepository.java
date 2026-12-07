package com.onebyte.backend.domain.focus.repository;

import com.onebyte.backend.domain.focus.entity.FocusCalibration;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FocusCalibrationRepository extends JpaRepository<FocusCalibration, Long> {
}

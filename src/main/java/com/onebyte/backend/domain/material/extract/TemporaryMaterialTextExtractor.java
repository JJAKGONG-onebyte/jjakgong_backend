package com.onebyte.backend.domain.material.extract;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** 임시 구현 (local 전용). 실제 구현이 들어오면 이 파일을 삭제한다. */
@Component
@Profile("local")
public class TemporaryMaterialTextExtractor implements MaterialTextExtractor {

    @Override
    public String extract(Long materialId) {
        return """
                프로세스는 실행 중인 프로그램이다. 각 프로세스는 독립된 주소 공간을 가진다.
                스레드는 프로세스 안의 실행 단위이며, 코드·데이터·힙 영역을 공유하고 스택은 따로 가진다.
                문맥 교환은 CPU가 실행 대상을 바꿀 때 상태를 저장하고 복원하는 작업이다.
                교착 상태는 상호 배제, 점유 대기, 비선점, 순환 대기가 모두 성립할 때 발생할 수 있다.
                """;
    }
}

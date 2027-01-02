package com.bap.bank.audit.internal.application;

import com.bap.bank.audit.AuditEventCommand;
import com.bap.bank.audit.AuditFacade;
import com.bap.bank.audit.internal.domain.AuditLogEntity;
import com.bap.bank.audit.internal.infrastructure.AuditLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** Ghi nhật ký cùng giao dịch nghiệp vụ hoặc trong giao dịch riêng, tùy loại sự kiện. */
@Service
public class AuditService implements AuditFacade {

    private static final Logger LOG = LoggerFactory.getLogger(AuditService.class);

    private final AuditLogRepository repository;
    private final TransactionTemplate securityTransaction;

    public AuditService(AuditLogRepository repository, PlatformTransactionManager transactionManager) {
        this.repository = repository;
        // Xử lý lỗi khi mở hoặc xác nhận giao dịch cùng nơi xử lý lỗi khi chèn bản ghi.
        securityTransaction = new TransactionTemplate(transactionManager);
        securityTransaction.setPropagationBehavior(Propagation.REQUIRES_NEW.value());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordInCurrentTransaction(AuditEventCommand command) {
        // Bản ghi nhật ký và thay đổi nghiệp vụ phải cùng được xác nhận hoặc cùng bị hoàn tác.
        repository.save(new AuditLogEntity(command));
    }

    @Override
    public void recordSecurityEvent(AuditEventCommand command) {
        try {
            securityTransaction.executeWithoutResult(status -> repository.saveAndFlush(new AuditLogEntity(command)));
        } catch (DataAccessException | TransactionException exception) {
            // Thông báo lỗi SQL có thể chứa dữ liệu của bản ghi. Giữ nguyên phản hồi HTTP về lỗi bảo mật.
            LOG.warn("Could not persist security audit event ({})", exception.getClass().getSimpleName());
        }
    }
}

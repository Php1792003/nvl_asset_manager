// backend/src/test/java/com/school/asset/service/LoanServiceTest.java
package com.school.asset.service;

import com.school.asset.config.AppProperties;
import com.school.asset.dto.LoanIssueForm;
import com.school.asset.dto.LoanReturnForm;
import com.school.asset.dto.LoanReturnResult;
import com.school.asset.entity.Asset;
import com.school.asset.entity.Category;
import com.school.asset.entity.DamageReport;
import com.school.asset.entity.Loan;
import com.school.asset.entity.LoanExtensionRequest;
import com.school.asset.entity.Notification;
import com.school.asset.entity.ProcurementRequest;
import com.school.asset.entity.User;
import com.school.asset.entity.enums.AssetStatus;
import com.school.asset.entity.enums.ConditionLevel;
import com.school.asset.entity.enums.DamageCause;
import com.school.asset.entity.enums.DamageSeverity;
import com.school.asset.entity.enums.DamagedReturnAction;
import com.school.asset.entity.enums.ExtensionStatus;
import com.school.asset.entity.enums.LoanStatus;
import com.school.asset.entity.enums.ProcurementType;
import com.school.asset.entity.enums.Role;
import com.school.asset.event.AssetHealthRecalculateEvent;
import com.school.asset.exception.BusinessException;
import com.school.asset.repository.AssetRepository;
import com.school.asset.repository.DamageReportRepository;
import com.school.asset.repository.LoanExtensionRequestRepository;
import com.school.asset.repository.LoanRepository;
import com.school.asset.repository.NotificationRepository;
import com.school.asset.repository.ProcurementRequestRepository;
import com.school.asset.repository.UserRepository;
import com.school.asset.security.CustomUserDetails;
import com.school.asset.util.AppConstants;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LoanServiceTest {

    @Mock
    private AssetRepository assetRepository;
    @Mock
    private LoanRepository loanRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private DamageReportRepository damageReportRepository;
    @Mock
    private ProcurementRequestRepository procurementRequestRepository;
    @Mock
    private LoanExtensionRequestRepository extensionRequestRepository;
    @Mock
    private NotificationRepository notificationRepository;
    @Mock
    private FileStorageService fileStorageService;
    @Mock
    private AuditLogService auditLogService;
    @Mock
    private LoanSlipPdfService loanSlipPdfService;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private AppProperties appProperties;
    private LoanService loanService;
    private User managerUser;
    private User teacherUser;

    @BeforeEach
    void setUp() {
        appProperties = new AppProperties();
        loanService = new LoanService(
                assetRepository,
                loanRepository,
                userRepository,
                damageReportRepository,
                procurementRequestRepository,
                extensionRequestRepository,
                notificationRepository,
                fileStorageService,
                auditLogService,
                loanSlipPdfService,
                appProperties,
                eventPublisher
        );

        managerUser = createUser(10L, "manager", "Trần Thị Bình", Role.MANAGER);
        teacherUser = createUser(20L, "teacher", "Lê Văn Cường", Role.TEACHER);

        CustomUserDetails principal = new CustomUserDetails(managerUser);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("issueLoan succeeds for AVAILABLE loanable asset, sets ON_LOAN, saves notification & audit")
    void issueLoan_validRequest_createsActiveLoanAndNotifiesBorrower() {
        Asset asset = createAsset(1L, AssetStatus.AVAILABLE, true);
        LoanIssueForm form = buildIssueForm(1L, teacherUser.getId(), AppConstants.today().plusDays(7));

        when(assetRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(asset));
        when(loanRepository.existsByAssetIdAndReturnedAtIsNull(1L)).thenReturn(false);
        when(userRepository.findWithDepartmentById(teacherUser.getId())).thenReturn(Optional.of(teacherUser));
        when(loanRepository.existsByBorrowerIdAndReturnedAtIsNullAndDueDateBefore(
                teacherUser.getId(), AppConstants.today())).thenReturn(false);
        when(userRepository.findById(managerUser.getId())).thenReturn(Optional.of(managerUser));
        when(loanRepository.save(any(Loan.class))).thenAnswer(inv -> {
            Loan l = inv.getArgument(0);
            l.setId(101L);
            return l;
        });

        Loan saved = loanService.issueLoan(form);

        assertThat(saved.getStatus()).isEqualTo(LoanStatus.ACTIVE);
        assertThat(saved.getBorrower()).isEqualTo(teacherUser);
        assertThat(asset.getStatus()).isEqualTo(AssetStatus.ON_LOAN);
        verify(notificationRepository).save(any(Notification.class));
        verify(auditLogService).log(any(), any(), any(), any());
    }

    @Test
    @DisplayName("issueLoan blocks duplicate open loan on the same asset")
    void issueLoan_whenOpenLoanAlreadyExists_throwsBusinessException() {
        Asset asset = createAsset(1L, AssetStatus.AVAILABLE, true);
        LoanIssueForm form = buildIssueForm(1L, teacherUser.getId(), AppConstants.today().plusDays(7));

        when(assetRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(asset));
        when(loanRepository.existsByAssetIdAndReturnedAtIsNull(1L)).thenReturn(true);

        assertThatThrownBy(() -> loanService.issueLoan(form))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("phiếu mượn chưa trả");

        verify(loanRepository, never()).save(any());
    }

    @Test
    @DisplayName("issueLoan blocks non-loanable asset categories")
    void issueLoan_nonLoanableCategory_throwsBusinessException() {
        Asset asset = createAsset(2L, AssetStatus.AVAILABLE, false);
        LoanIssueForm form = buildIssueForm(2L, teacherUser.getId(), AppConstants.today().plusDays(7));

        when(assetRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(asset));

        assertThatThrownBy(() -> loanService.issueLoan(form))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("không thuộc danh mục cho mượn");

        verify(loanRepository, never()).save(any());
    }

    @Test
    @DisplayName("issueLoan blocks borrower who currently has overdue equipment when blockIfOverdue=true")
    void issueLoan_borrowerHasOverdueLoan_throwsBusinessException() {
        Asset asset = createAsset(3L, AssetStatus.AVAILABLE, true);
        LoanIssueForm form = buildIssueForm(3L, teacherUser.getId(), AppConstants.today().plusDays(5));

        when(assetRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(asset));
        when(loanRepository.existsByAssetIdAndReturnedAtIsNull(3L)).thenReturn(false);
        when(userRepository.findWithDepartmentById(teacherUser.getId())).thenReturn(Optional.of(teacherUser));
        when(loanRepository.existsByBorrowerIdAndReturnedAtIsNullAndDueDateBefore(
                teacherUser.getId(), AppConstants.today())).thenReturn(true);

        assertThatThrownBy(() -> loanService.issueLoan(form))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("quá hạn chưa trả");

        verify(loanRepository, never()).save(any());
    }

    @Test
    @DisplayName("issueLoan rejects past due date and due dates exceeding 90 days")
    void issueLoan_invalidDueDates_throwBusinessException() {
        LoanIssueForm pastForm = buildIssueForm(1L, teacherUser.getId(), AppConstants.today().minusDays(1));
        assertThatThrownBy(() -> loanService.issueLoan(pastForm))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("quá khứ");

        LoanIssueForm tooFarForm = buildIssueForm(1L, teacherUser.getId(), AppConstants.today().plusDays(91));
        assertThatThrownBy(() -> loanService.issueLoan(tooFarForm))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("90 ngày");
    }

    @Test
    @DisplayName("returnLoan on time with GOOD condition restores AVAILABLE and publishes health event")
    void returnLoan_onTimeGood_restoresAvailableAndPublishesEvent() {
        Asset asset = createAsset(5L, AssetStatus.ON_LOAN, true);
        Loan loan = createOpenLoan(50L, asset, teacherUser, AppConstants.today().plusDays(2));

        LoanReturnForm form = new LoanReturnForm();
        form.setConditionOnReturn(ConditionLevel.GOOD);
        form.setReturnNote("Đủ phụ kiện");

        when(loanRepository.findWithDetailsById(50L)).thenReturn(Optional.of(loan));
        when(assetRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(asset));
        when(userRepository.findById(managerUser.getId())).thenReturn(Optional.of(managerUser));
        when(loanRepository.save(any(Loan.class))).thenAnswer(inv -> inv.getArgument(0));
        when(extensionRequestRepository.findByLoanIdOrderByCreatedAtDesc(50L)).thenReturn(List.of());

        Loan returned = loanService.returnLoan(50L, form, null);

        assertThat(returned.getStatus()).isEqualTo(LoanStatus.RETURNED);
        assertThat(returned.getLateDays()).isZero();
        assertThat(asset.getStatus()).isEqualTo(AssetStatus.AVAILABLE);
        assertThat(asset.getConditionLevel()).isEqualTo(ConditionLevel.GOOD);

        verify(damageReportRepository, never()).save(any());
        verify(eventPublisher).publishEvent(new AssetHealthRecalculateEvent(5L, "LOAN_RETURNED"));
    }

    @Test
    @DisplayName("returnLoan late with DAMAGED condition marks BROKEN, auto-creates DamageReport, cancels pending extension")
    void returnLoan_lateAndDamaged_setsBrokenAndAutoCreatesDamageReport() {
        Asset asset = createAsset(6L, AssetStatus.ON_LOAN, true);
        Loan loan = createOpenLoan(60L, asset, teacherUser, AppConstants.today().minusDays(4));

        LoanExtensionRequest pendingExt = new LoanExtensionRequest();
        pendingExt.setId(9L);
        pendingExt.setLoan(loan);
        pendingExt.setStatus(ExtensionStatus.PENDING);

        LoanReturnForm form = new LoanReturnForm();
        form.setConditionOnReturn(ConditionLevel.DAMAGED);
        form.setDamageSeverity(DamageSeverity.HIGH);
        form.setDamageCause(DamageCause.USER_FAULT);
        form.setDamagedAction(DamagedReturnAction.PROPOSE_DISPOSAL);
        form.setReturnNote("Vỡ màn hình");

        User adminUser = createUser(1L, "admin", "Nguyễn Văn An", Role.ADMIN);

        when(loanRepository.findWithDetailsById(60L)).thenReturn(Optional.of(loan));
        when(assetRepository.findByIdForUpdate(6L)).thenReturn(Optional.of(asset));
        when(userRepository.findById(managerUser.getId())).thenReturn(Optional.of(managerUser));
        when(userRepository.findByRoleAndEnabledTrue(Role.ADMIN)).thenReturn(List.of(adminUser));
        when(loanRepository.save(any(Loan.class))).thenAnswer(inv -> inv.getArgument(0));
        when(extensionRequestRepository.findByLoanIdOrderByCreatedAtDesc(60L)).thenReturn(List.of(pendingExt));
        when(damageReportRepository.save(any(DamageReport.class))).thenAnswer(inv -> {
            DamageReport dr = inv.getArgument(0);
            dr.setId(77L);
            return dr;
        });
        when(procurementRequestRepository.save(any(ProcurementRequest.class))).thenAnswer(inv -> {
            ProcurementRequest pr = inv.getArgument(0);
            pr.setId(88L);
            return pr;
        });

        LoanReturnResult result = loanService.returnLoanWithOutcome(60L, form, null);
        Loan returned = result.loan();

        assertThat(returned.getStatus()).isEqualTo(LoanStatus.RETURNED);
        assertThat(returned.getLateDays()).isEqualTo(4);
        assertThat(asset.getStatus()).isEqualTo(AssetStatus.BROKEN);
        assertThat(pendingExt.getStatus()).isEqualTo(ExtensionStatus.CANCELLED);
        assertThat(result.disposalRequest()).isNotNull();
        assertThat(result.disposalRequest().getType()).isEqualTo(ProcurementType.DISPOSAL);
        assertThat(result.notifiedAdmins()).isTrue();

        ArgumentCaptor<DamageReport> reportCaptor = ArgumentCaptor.forClass(DamageReport.class);
        verify(damageReportRepository).save(reportCaptor.capture());
        assertThat(reportCaptor.getValue().getSeverity()).isEqualTo(DamageSeverity.HIGH);
        assertThat(reportCaptor.getValue().getDescription()).contains("Vỡ màn hình");

        verify(eventPublisher).publishEvent(new AssetHealthRecalculateEvent(6L, "LOAN_RETURNED"));
    }

    @Test
    @DisplayName("returnLoan with DAMAGED condition requires non-empty return note")
    void returnLoan_damagedWithoutNote_throwsBusinessException() {
        Asset asset = createAsset(7L, AssetStatus.ON_LOAN, true);
        Loan loan = createOpenLoan(70L, asset, teacherUser, AppConstants.today().plusDays(1));

        LoanReturnForm form = new LoanReturnForm();
        form.setConditionOnReturn(ConditionLevel.DAMAGED);
        form.setReturnNote("   ");

        when(loanRepository.findWithDetailsById(70L)).thenReturn(Optional.of(loan));

        assertThatThrownBy(() -> loanService.returnLoanWithOutcome(70L, form, null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("mô tả chi tiết lỗi");
    }

    private User createUser(Long id, String username, String fullName, Role role) {
        User u = new User();
        u.setId(id);
        u.setUsername(username);
        u.setPasswordHash("hashed");
        u.setFullName(fullName);
        u.setRole(role);
        u.setEnabled(true);
        return u;
    }

    private Asset createAsset(Long id, AssetStatus status, boolean loanable) {
        Category cat = new Category();
        cat.setId(1L);
        cat.setName("Laptop");
        cat.setLoanable(loanable);
        cat.setDefaultLoanDays(7);
        cat.setDefaultLifespanYears(5);

        Asset asset = new Asset();
        asset.setId(id);
        asset.setAssetCode("TB-2026-0000" + id);
        asset.setName("Laptop Dell");
        asset.setCategory(cat);
        asset.setStatus(status);
        asset.setConditionLevel(ConditionLevel.GOOD);
        return asset;
    }

    private LoanIssueForm buildIssueForm(Long assetId, Long borrowerId, LocalDate dueDate) {
        LoanIssueForm form = new LoanIssueForm();
        form.setAssetId(assetId);
        form.setBorrowerId(borrowerId);
        form.setDueDate(dueDate);
        form.setConditionOnIssue(ConditionLevel.GOOD);
        form.setPurpose("Giảng dạy");
        return form;
    }

    private Loan createOpenLoan(Long id, Asset asset, User borrower, LocalDate dueDate) {
        Loan loan = new Loan();
        loan.setId(id);
        loan.setAsset(asset);
        loan.setBorrower(borrower);
        loan.setIssuedBy(managerUser);
        loan.setIssuedAt(AppConstants.now().minusDays(10));
        loan.setDueDate(dueDate);
        loan.setStatus(LoanStatus.ACTIVE);
        loan.setConditionOnIssue(ConditionLevel.GOOD);
        return loan;
    }
}

package ai.synforge.common.port.fake.execution;

import ai.synforge.common.port.PassportService;
import ai.synforge.common.port.PortException;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class FakePassportService implements PassportService {

    private final Map<UUID, Map<Integer, PassportSnapshot>> passports = new ConcurrentHashMap<>();
    private final Map<UUID, EmployeeEvidenceStats> statsByEmployee = new ConcurrentHashMap<>();

    public void put(PassportSnapshot snapshot) {
        passports
                .computeIfAbsent(snapshot.taskId(), ignored -> new ConcurrentHashMap<>())
                .put(snapshot.version(), snapshot);
    }

    public void putEvidenceStats(UUID employeeId, EmployeeEvidenceStats stats) {
        statsByEmployee.put(employeeId, stats);
    }

    @Override
    public Optional<PassportSnapshot> current(UUID taskId) {
        Map<Integer, PassportSnapshot> versions = passports.get(taskId);
        if (versions == null || versions.isEmpty()) {
            return Optional.empty();
        }
        return versions.values().stream().max(Comparator.comparingInt(PassportSnapshot::version));
    }

    @Override
    public Optional<PassportSnapshot> version(UUID taskId, int version) {
        Map<Integer, PassportSnapshot> versions = passports.get(taskId);
        if (versions == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(versions.get(version));
    }

    @Override
    public List<PassportItem> unverifiedItems(UUID taskId) {
        return current(taskId)
                .map(p -> p.items().stream().filter(i -> i.label() == Label.NOT_VERIFIED).toList())
                .orElse(List.of());
    }

    @Override
    public EmployeeEvidenceStats evidenceStats(UUID employeeId) {
        return statsByEmployee.getOrDefault(employeeId, new EmployeeEvidenceStats(0, 0, 0));
    }

    @Override
    public synchronized PassportSnapshot seal(UUID taskId, UUID approvalId) {
        PassportSnapshot latest = current(taskId)
                .orElseThrow(() -> new PortException(PortException.Code.NOT_FOUND, "No passport for task: " + taskId));
        if (latest.status() == Status.SEALED) {
            if (approvalId.equals(latest.decisionApprovalId())) {
                return latest;
            }
            throw new PortException(PortException.Code.INVALID_STATE, "Passport already sealed for another approval");
        }
        if (latest.status() == Status.SUPERSEDED) {
            throw new PortException(PortException.Code.INVALID_STATE, "Cannot seal a superseded passport");
        }
        PassportSnapshot sealed = new PassportSnapshot(
                latest.id(),
                latest.taskId(),
                latest.runId(),
                latest.version(),
                Status.SEALED,
                latest.headSha(),
                latest.contentHash(),
                latest.previousHash(),
                latest.signature(),
                latest.keyId(),
                latest.documentArtifactId(),
                approvalId,
                latest.issuedAt(),
                Instant.now(),
                latest.items());
        passports.get(taskId).put(sealed.version(), sealed);
        return sealed;
    }
}

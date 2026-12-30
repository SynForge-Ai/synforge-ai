-- C6-03 (docs/ADRs.md): explicit path globs enforced deterministically by PolicyEngine,
-- kept separate from human-readable work_contracts.exclusions.

ALTER TABLE work_contracts
  ADD COLUMN excluded_paths jsonb NOT NULL DEFAULT '[]';

-- Keep approved/superseded immutability guard covering excluded_paths as well as risks.
CREATE OR REPLACE FUNCTION prevent_approved_contract_mutation() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF OLD.status = 'superseded' THEN
    RAISE EXCEPTION 'superseded work_contracts row is immutable; % is not permitted (id=%)', TG_OP, OLD.id;
  END IF;
  IF OLD.status = 'approved' THEN
    IF TG_OP = 'DELETE' THEN
      RAISE EXCEPTION 'approved work_contracts row cannot be deleted (id=%)', OLD.id;
    END IF;
    IF NEW.status = 'superseded'
       AND NEW.id IS NOT DISTINCT FROM OLD.id
       AND NEW.task_id IS NOT DISTINCT FROM OLD.task_id
       AND NEW.version IS NOT DISTINCT FROM OLD.version
       AND NEW.plan IS NOT DISTINCT FROM OLD.plan
       AND NEW.exclusions IS NOT DISTINCT FROM OLD.exclusions
       AND NEW.excluded_paths IS NOT DISTINCT FROM OLD.excluded_paths
       AND NEW.assumptions IS NOT DISTINCT FROM OLD.assumptions
       AND NEW.risks IS NOT DISTINCT FROM OLD.risks
       AND NEW.estimate_low_micro IS NOT DISTINCT FROM OLD.estimate_low_micro
       AND NEW.estimate_high_micro IS NOT DISTINCT FROM OLD.estimate_high_micro
       AND NEW.budget_cap_micro IS NOT DISTINCT FROM OLD.budget_cap_micro
       AND NEW.base_commit_sha IS NOT DISTINCT FROM OLD.base_commit_sha
       AND NEW.content_hash IS NOT DISTINCT FROM OLD.content_hash
       AND NEW.created_at IS NOT DISTINCT FROM OLD.created_at THEN
      RETURN NEW;
    END IF;
    RAISE EXCEPTION 'approved work_contracts row is immutable except transitioning to superseded (id=%)', OLD.id;
  END IF;
  IF TG_OP = 'DELETE' THEN
    RETURN OLD;
  END IF;
  RETURN NEW;
END;
$$;

CREATE INDEX idx_member_status ON member(status);
CREATE INDEX idx_member_role ON member(role);
CREATE INDEX idx_member_created_at ON member(created_at);
CREATE INDEX idx_member_status_created ON member(status, created_at);
CREATE INDEX idx_member_last_login ON member(last_login_at);
CREATE INDEX idx_member_withdrawn ON member(status, withdrawn_at);

CREATE INDEX idx_audit_actor ON audit_log(actor_id);
CREATE INDEX idx_audit_target ON audit_log(target_member_id);
CREATE INDEX idx_audit_action ON audit_log(action);
CREATE INDEX idx_audit_created ON audit_log(created_at);
CREATE INDEX idx_audit_target_created ON audit_log(target_member_id, created_at);

CREATE INDEX idx_login_member ON login_history(member_id, created_at);
CREATE INDEX idx_login_email ON login_history(email, created_at);
CREATE INDEX idx_login_result ON login_history(result, created_at);
CREATE INDEX idx_login_created ON login_history(created_at);

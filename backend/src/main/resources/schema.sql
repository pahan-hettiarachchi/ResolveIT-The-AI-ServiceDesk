CREATE TABLE IF NOT EXISTS users (
  id BIGSERIAL PRIMARY KEY,
  name VARCHAR(100) NOT NULL,
  email VARCHAR(150) UNIQUE NOT NULL,
  password_hash VARCHAR(100) NOT NULL,
  role VARCHAR(20) NOT NULL CHECK
    (role IN ('EMPLOYEE','TECHNICIAN','ADMIN'))
);
CREATE TABLE IF NOT EXISTS tickets (
  id BIGSERIAL PRIMARY KEY,
  title VARCHAR(150) NOT NULL,
  description TEXT NOT NULL,
  category VARCHAR(30) NOT NULL,
  priority VARCHAR(10) NOT NULL CHECK
    (priority IN ('LOW','MEDIUM','HIGH','CRITICAL')),
  status VARCHAR(20) NOT NULL DEFAULT 'OPEN' CHECK
    (status IN ('OPEN','IN_PROGRESS','RESOLVED','CLOSED')),
  created_by BIGINT NOT NULL REFERENCES users(id),
  assigned_to BIGINT REFERENCES users(id),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  due_at TIMESTAMPTZ NOT NULL,
  resolved_at TIMESTAMPTZ
);
CREATE TABLE IF NOT EXISTS ticket_history (
  id BIGSERIAL PRIMARY KEY,
  ticket_id BIGINT NOT NULL REFERENCES tickets(id),
  actor_id BIGINT NOT NULL REFERENCES users(id),
  action TEXT NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE IF NOT EXISTS articles (
  id BIGSERIAL PRIMARY KEY,
  title VARCHAR(150) UNIQUE NOT NULL,
  content TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS tickets_owner_idx ON tickets(created_by);
CREATE INDEX IF NOT EXISTS tickets_assignee_idx ON tickets(assigned_to);
CREATE INDEX IF NOT EXISTS history_ticket_idx ON ticket_history(ticket_id);
INSERT INTO articles(title,content) VALUES
  ('VPN connection issue','Check your connection and contact IT if the VPN fails.'),
  ('Password reset','Use the approved password reset portal or contact IT.')
ON CONFLICT (title) DO NOTHING;

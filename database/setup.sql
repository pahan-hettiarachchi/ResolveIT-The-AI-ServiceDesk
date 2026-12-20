-- Run in pgAdmin while connected to postgres, one statement at a time.
CREATE ROLE resolveit_app LOGIN PASSWORD 'CHANGE_ME_LOCAL';
CREATE DATABASE resolveit OWNER resolveit_app;

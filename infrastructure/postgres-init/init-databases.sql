-- Single shared PostgreSQL database for CloudOptima Agentic
SELECT 'CREATE DATABASE cloudoptima'
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'cloudoptima')\gexec

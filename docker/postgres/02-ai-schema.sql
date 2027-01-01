-- Tài khoản và schema riêng của AI Service (AD-21); bảng do Alembic của repo satelite tạo
\getenv ai_password AI_DB_PASSWORD
CREATE ROLE vosor_ai LOGIN PASSWORD :'ai_password';
CREATE SCHEMA ai AUTHORIZATION vosor_ai;

-- Fixed lists. The skills of each entry are mapped in code (RoleStackMatcher), and the app does not
-- start unless both agree: change them together, here with a new migration.
create table roles (
    id   text primary key,
    name text not null
);

create unique index roles_name_key on roles (lower(name));

create table stacks (
    id   text primary key,
    name text not null
);

create unique index stacks_name_key on stacks (lower(name));

insert into roles (id, name) values
    ('backend-developer', 'Back-end Developer'),
    ('frontend-developer', 'Front-end Developer'),
    ('fullstack-developer', 'Full-stack Developer'),
    ('mobile-developer', 'Mobile Developer'),
    ('android-developer', 'Android Developer'),
    ('ios-developer', 'iOS Developer'),
    ('devops-engineer', 'DevOps Engineer'),
    ('cloud-engineer', 'Cloud Engineer'),
    ('site-reliability-engineer', 'Site Reliability Engineer'),
    ('data-engineer', 'Data Engineer'),
    ('data-scientist', 'Data Scientist'),
    ('machine-learning-engineer', 'Machine Learning Engineer'),
    ('ai-engineer', 'AI Engineer'),
    ('data-analyst', 'Data Analyst'),
    ('bi-developer', 'BI Developer'),
    ('qa-engineer', 'QA Engineer'),
    ('database-administrator', 'Database Administrator'),
    ('system-administrator', 'System Administrator'),
    ('project-manager', 'Project Manager'),
    ('product-manager', 'Product Manager'),
    ('ui-ux-designer', 'UI/UX Designer'),
    ('java-developer', 'Java Developer'),
    ('dotnet-developer', '.NET Developer'),
    ('python-developer', 'Python Developer'),
    ('php-developer', 'PHP Developer'),
    ('wordpress-developer', 'WordPress Developer'),
    ('nodejs-developer', 'Node.js Developer'),
    ('go-developer', 'Go Developer'),
    ('flutter-developer', 'Flutter Developer'),
    ('react-native-developer', 'React Native Developer'),
    ('power-platform-developer', 'Power Platform Developer');

insert into stacks (id, name) values
    ('mern', 'MERN'),
    ('mean', 'MEAN'),
    ('mevn', 'MEVN'),
    ('pern', 'PERN'),
    ('lamp', 'LAMP'),
    ('t3', 'T3'),
    ('jamstack', 'JAMstack'),
    ('vilt', 'VILT'),
    ('farm', 'FARM'),
    ('django-react', 'Django + React'),
    ('spring-boot-react', 'Spring Boot + React'),
    ('spring-boot-angular', 'Spring Boot + Angular'),
    ('dotnet-angular', '.NET + Angular'),
    ('dotnet-azure', '.NET on Azure'),
    ('aws-serverless', 'AWS Serverless'),
    ('flutter-firebase', 'Flutter + Firebase'),
    ('cloud-native', 'Cloud Native'),
    ('pydata', 'PyData'),
    ('langchain-rag', 'LangChain RAG');

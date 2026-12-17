-- Formulários de usuários e acessos (1.x), segunda leva do Solicita Login:
--  * cargo escolhido no novo cadastro de Ocupações (CBO) e unidade escolhida em Unidades e endereços;
--  * seção "Dados da Saúde" (CNS, conselho de classe, microárea, endereço) quando o sistema escolhido pede;
--  * dados do estágio quando o colaborador é estagiário;
--  * usuário de referência opcional: sem ele, a pessoa descreve os acessos e a TI configura à mão;
--  * termo de responsabilidade e declaração de veracidade aceitos no envio (texto e SHA-256 guardados).
-- Só muda o que ainda está como veio no catálogo padrão e não acrescenta pergunta que o formulário já tenha.

-- ========== Cadastro de ocupações (CBO) ==========
CREATE TABLE itsm.ocupacao (
    id              int8         NOT NULL,
    codigo          varchar(10)  NULL,
    nome            varchar(200) NOT NULL,
    exige_microarea bool         NOT NULL DEFAULT false,
    ativo           bool         NOT NULL DEFAULT true,
    creator         varchar(64)  NULL DEFAULT '',
    create_time     timestamp    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater         varchar(64)  NULL DEFAULT '',
    update_time     timestamp    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted         int2         NOT NULL DEFAULT 0,
    CONSTRAINT pk_itsm_ocupacao PRIMARY KEY (id)
);
CREATE SEQUENCE itsm.ocupacao_seq START 1;
COMMENT ON TABLE itsm.ocupacao IS 'Ocupações (CBO) oferecidas nas perguntas do tipo ocupacao dos formulários do catálogo';
COMMENT ON COLUMN itsm.ocupacao.exige_microarea IS 'Agente comunitário e afins: a seção da Saúde pede a microárea';

-- Lista do Solicita Login (ativas, sem nomes repetidos); outra instituição adapta na tela
INSERT INTO itsm.ocupacao (id, codigo, nome, exige_microarea, creator, updater)
SELECT nextval('itsm.ocupacao_seq'), o.codigo, o.nome, o.microarea, '1', '1'
FROM (VALUES
('10210', 'Oficial do Exército', false),
('111250', 'Prefeito', false),
('111255', 'Vice-Prefeito', false),
('111505', 'Especialista de políticas públicas e gestão governamental - EPPGG', false),
('111510', 'Analista de planejamento e orçamento - APO', false),
('131115', 'Gerente de serviços culturais', false),
('131120', 'Gerente de serviços sociais', false),
('131210', 'Gerente de serviços de saúde', false),
('131215', 'Tecnólogo em gestão hospitalar', false),
('131220', 'Gerontólogo', false),
('1312C1', 'Sanitarista', false),
('131310', 'Diretor de instituição educacional pública', false),
('131320', 'Gerente de serviços educacionais da área pública', false),
('141205', 'Gerente de produção e operações', false),
('141305', 'Gerente de produção e operações da construção civil e obras públicas', false),
('142105', 'Gerente administrativo', false),
('142205', 'Gerente de recursos humanos', false),
('142210', 'Gerente de departamento pessoal', false),
('142310', 'Gerente de comunicação', false),
('142325', 'Relações públicas', false),
('142340', 'Ouvidor', false),
('142405', 'Gerente de compras', false),
('142410', 'Gerente de suprimentos', false),
('142415', 'Gerente de almoxarifado', false),
('142505', 'Gerente de rede', false),
('142510', 'Gerente de desenvolvimento de sistemas', false),
('142515', 'Gerente de produção de tecnologia da informação', false),
('142520', 'Gerente de projetos de tecnologia da informação', false),
('142525', 'Gerente de segurança de tecnologia da informação', false),
('142530', 'Gerente de suporte técnico de tecnologia da informação', false),
('142605', 'Gerente de Pesquisa e Desenvolvimento (P&D)', false),
('142705', 'Gerente de projetos e serviços de manutenção', false),
('201205', 'Pesquisador em metrologia', false),
('211115', 'Matemático', false),
('211205', 'Estatístico', false),
('212205', 'Engenheiro de aplicativos em computação', false),
('212210', 'Engenheiro de equipamentos em computação', false),
('212305', 'Administrador de banco de dados', false),
('212310', 'Administrador de redes', false),
('212320', 'Administrador em segurança da informação', false),
('212405', 'Analista de desenvolvimento de sistemas', false),
('212410', 'Analista de redes e de comunicação de dados', false),
('212415', 'Analista de sistemas de automação', false),
('212420', 'Analista de suporte computacional', false),
('213105', 'Físico', false),
('213205', 'Químico', false),
('214005', 'Engenheiro ambiental', false),
('214010', 'Tecnólogo em meio ambiente', false),
('214105', 'Arquiteto de edificações', false),
('214110', 'Arquiteto de interiores', false),
('214115', 'Arquiteto de patrimônio', false),
('214120', 'Arquiteto paisagista', false),
('214125', 'Arquiteto urbanista', false),
('214130', 'Urbanista', false),
('214205', 'Engenheiro civil', false),
('214280', 'Tecnólogo em construção civil', false),
('214305', 'Engenheiro eletricista', false),
('214315', 'Engenheiro eletricista de manutenção', false),
('214320', 'Engenheiro eletricista de projetos', false),
('214335', 'Engenheiro de manutenção de telecomunicações', false),
('214340', 'Engenheiro de telecomunicações', false),
('214350', 'Engenheiro de redes de comunicação', false),
('214360', 'Tecnólogo em eletricidade', false),
('214370', 'Tecnólogo em telecomunicações', false),
('214605', 'Engenheiro de materiais', false),
('214805', 'Engenheiro agrimensor', false),
('214905', 'Engenheiro de produção', false),
('214915', 'Engenheiro de segurança do trabalho', false),
('221105', 'Biólogo', false),
('221205', 'Biomédico', false),
('222105', 'Engenheiro agrícola', false),
('222110', 'Engenheiro agrônomo', false),
('222120', 'Engenheiro florestal', false),
('222205', 'Engenheiro de alimentos', false),
('222215', 'Tecnólogo em alimentos', false),
('223119', 'Médico em eletroencefalografia', false),
('2231A1', 'Médico broncoesofalogista', false),
('2231F8', 'Médico em medicina preventiva e social', false),
('2231F9', 'Médico residente', false),
('2231G1', 'Médico Cardiologista Intervencionista', false),
('223204', 'Cirurgião dentista - auditor', false),
('223208', 'Cirurgião dentista - clínico geral', false),
('223212', 'Cirurgião dentista - endodontista', false),
('223216', 'Cirurgião dentista - epidemiologista', false),
('223220', 'Cirurgião dentista - estomatologista', false),
('223224', 'Cirurgião dentista - implantodontista', false),
('223228', 'Cirurgião dentista - odontogeriatra', false),
('223232', 'Cirurgião dentista - odontologista legal', false),
('223236', 'Cirurgião dentista - odontopediatra', false),
('223240', 'Cirurgião dentista - ortopedista e ortodontista', false),
('223244', 'Cirurgião dentista - patologista bucal', false),
('223248', 'Cirurgião dentista - periodontista', false),
('223252', 'Cirurgião dentista - protesiólogo bucomaxilofacial', false),
('223256', 'Cirurgião dentista - protesista', false),
('223260', 'Cirurgião dentista - radiologista', false),
('223264', 'Cirurgião dentista - reabilitador oral', false),
('223268', 'Cirurgião dentista - traumatologista bucomaxilofacial', false),
('223272', 'Cirurgião dentista de saúde coletiva', false),
('223276', 'Cirurgião dentista - odontologia do trabalho', false),
('223280', 'Cirurgião dentista - dentística', false),
('223284', 'Cirurgião dentista - disfunção temporomandibular e dor orofacial', false),
('223288', 'Cirurgião dentista - odontologia para pacientes com necessidades especiais', false),
('223293', 'Cirurgião-dentista da estratégia de saúde da família', false),
('223305', 'Médico veterinário', false),
('223310', 'Zootecnista', false),
('223405', 'Farmacêutico', false),
('223430', 'Farmacêutico em saúde pública', false),
('223505', 'Enfermeiro', false),
('223510', 'Enfermeiro auditor', false),
('223530', 'Enfermeiro do trabalho', false),
('223535', 'Enfermeiro nefrologista', false),
('223540', 'Enfermeiro neonatologista', false),
('223545', 'Enfermeiro obstétrico', false),
('223550', 'Enfermeiro psiquiátrico', false),
('223555', 'Enfermeiro puericultor e pediátrico', false),
('223560', 'Enfermeiro sanitarista', false),
('223565', 'Enfermeiro da estratégia de saúde da família', false),
('223605', 'Fisioterapeuta geral', false),
('223625', 'Fisioterapeuta respiratória', false),
('223630', 'Fisioterapeuta neurofuncional', false),
('223635', 'Fisioterapeuta traumato-ortopédica funcional', false),
('223640', 'Fisioterapeuta osteopata', false),
('223645', 'Fisioterapeuta quiropraxista', false),
('223650', 'Fisioterapeuta acupunturista', false),
('223655', 'Fisioterapeuta esportivo', false),
('223660', 'Fisioterapeuta do trabalho', false),
('2236I1', 'Técnico em orientação e mobilidade de cegos e deficientes visuais', false),
('223710', 'Nutricionista', false),
('223810', 'Fonoaudiólogo', false),
('223815', 'Fonoaudiólogo educacional', false),
('223820', 'Fonoaudiólogo em audiologia', false),
('223825', 'Fonoaudiólogo em disfagia', false),
('223830', 'Fonoaudiólogo em linguagem', false),
('223835', 'Fonoaudiólogo em motricidade orofacial', false),
('223840', 'Fonoaudiólogo em saúde coletiva', false),
('223845', 'Fonoaudiólogo em voz', false),
('223905', 'Terapeuta ocupacional', false),
('22410', 'Profissional de educação física na saúde', false),
('224120', 'Preparador físico', false),
('224125', 'Técnico de desporto individual e coletivo (exceto futebol)', false),
('224135', 'Treinador profissional de futebol', false),
('225103', 'Médico infectologista', false),
('225105', 'Médico acupunturista', false),
('225109', 'Médico nefrologista', false),
('225110', 'Médico alergista e imunologista', false),
('225112', 'Médico neurologista', false),
('225115', 'Médico angiologista', false),
('225118', 'Médico nutrologista', false),
('225120', 'Médico cardiologista', false),
('225121', 'Médico oncologista clínico', false),
('225122', 'Médico cancerologista pediátrico', false),
('225124', 'Médico pediatra', false),
('225125', 'Médico clínico', false),
('225127', 'Médico pneumologista', false),
('225130', 'Médico de família e comunidade', false),
('225133', 'Médico psiquiatra', false),
('225135', 'Médico dermatologista', false),
('225136', 'Médico reumatologista', false),
('225139', 'Médico sanitarista', false),
('225140', 'Médico do trabalho', false),
('225142', 'Médico da estratégia de saúde da família', false),
('225145', 'Médico em medicina de tráfego', false),
('225148', 'Médico anatomopatologista', false),
('225150', 'Médico em medicina intensiva', false),
('225151', 'Médico anestesiologista', false),
('225154', 'Médico Antroposófico', false),
('225155', 'Médico endocrinologista e metabologista', false),
('225160', 'Médico fisiatra', false),
('225165', 'Médico gastroenterologista', false),
('225170', 'Médico generalista', false),
('225175', 'Médico geneticista', false),
('225180', 'Médico geriatra', false),
('225185', 'Médico hematologista', false),
('225195', 'Médico homeopata', false),
('225203', 'Médico em cirurgia vascular', false),
('225210', 'Médico cirurgião cardiovascular', false),
('225215', 'Médico cirurgião de cabeça e pescoço', false),
('225220', 'Médico cirurgião do aparelho digestivo', false),
('225225', 'Médico cirurgião geral', false),
('225230', 'Médico cirurgião pediátrico', false),
('225235', 'Médico cirurgião plástico', false),
('225240', 'Médico cirurgião torácico', false),
('225250', 'Médico ginecologista e obstetra', false),
('225255', 'Médico mastologista', false),
('225260', 'Médico neurocirurgião', false),
('225265', 'Médico oftalmologista', false),
('225270', 'Médico ortopedista e traumatologista', false),
('225275', 'Médico otorrinolaringologista', false),
('225280', 'Médico coloproctologista', false),
('225285', 'Médico urologista', false),
('225290', 'Médico cancerologista cirurgíco', false),
('225295', 'Médico cirurgião da mão', false),
('225305', 'Médico citopatologista', false),
('225310', 'Médico em endoscopia', false),
('225315', 'Médico em medicina nuclear', false),
('225320', 'Médico em radiologia e diagnóstico por imagem', false),
('225325', 'Médico patologista', false),
('225330', 'Médico radioterapeuta', false),
('225335', 'Médico patologista clínico / medicina laboratorial', false),
('225340', 'Médico hemoterapeuta', false),
('225345', 'Médico hiperbarista', false),
('225350', 'Médico neurofisiologista clínico', false),
('225355', 'Médico Radiologista Intervencionista', false),
('226105', 'Quiropraxista', false),
('231105', 'Professor de nível superior na educação infantil (quatro a seis anos)', false),
('231110', 'Professor de nível superior na educação infantil (zero a três anos)', false),
('231205', 'Professor da educação de jovens e adultos do ensino fundamental (primeira a quarta série)', false),
('231210', 'Professor de nível superior do ensino fundamental (primeira a quarta série)', false),
('231305', 'Professor de ciências exatas e naturais do ensino fundamental', false),
('231310', 'Professor de educação artística do ensino fundamental', false),
('231315', 'Professor de educação física do ensino fundamental', false),
('231320', 'Professor de geografia do ensino fundamental', false),
('231325', 'Professor de história do ensino fundamental', false),
('231330', 'Professor de língua estrangeira moderna do ensino fundamental', false),
('231335', 'Professor de língua portuguesa do ensino fundamental', false),
('231340', 'Professor de matemática do ensino fundamental', false),
('233105', 'Professor da área de meio ambiente', false),
('233110', 'Professor de desenho técnico', false),
('233115', 'Professor de técnicas agrícolas', false),
('233120', 'Professor de técnicas comerciais e secretariais', false),
('233125', 'Professor de técnicas de enfermagem', false),
('233130', 'Professor de técnicas industriais', false),
('233135', 'Professor de tecnologia e cálculo técnico', false),
('233205', 'Instrutor de aprendizagem e treinamento agropecuário', false),
('233210', 'Instrutor de aprendizagem e treinamento industrial', false),
('233215', 'Professor de aprendizagem e treinamento comercial', false),
('233220', 'Professor instrutor de ensino e aprendizagem agroflorestal', false),
('233225', 'Professor instrutor de ensino e aprendizagem em serviços', false),
('234616', 'Professor de língua inglesa', false),
('234620', 'Professor de língua espanhola', false),
('234624', 'Professor de língua portuguesa', false),
('234628', 'Professor de literatura brasileira', false),
('239205', 'Professor de alunos com deficiência auditiva e surdos', false),
('239210', 'Professor de alunos com deficiência física', false),
('239215', 'Professor de alunos com deficiência mental', false),
('239220', 'Professor de alunos com deficiência múltipla', false),
('239225', 'Professor de alunos com deficiência visual', false),
('239405', 'Coordenador pedagógico', false),
('239410', 'Orientador educacional', false),
('239415', 'Pedagogo', false),
('239420', 'Professor de técnicas e recursos audiovisuais', false),
('239425', 'Psicopedagogo', false),
('239430', 'Supervisor de ensino', false),
('241005', 'Advogado', false),
('241020', 'Advogado (direito público)', false),
('241035', 'Advogado (direito do trabalho)', false),
('241040', 'Consultor jurídico', false),
('241210', 'Procurador autárquico', false),
('241225', 'Procurador do município', false),
('251225', 'Economista do setor público', false),
('251505', 'Psicólogo educacional', false),
('251510', 'Psicólogo clínico', false),
('251605', 'Assistente social', false),
('252105', 'Administrador', false),
('252210', 'Contador', false),
('252215', 'Perito contábil', false),
('252305', 'Secretária executiva', false),
('252405', 'Analista de recursos humanos', false),
('252605', 'Gestor em segurança', false),
('254410', 'Fiscal de tributos municipal', false),
('254420', 'Técnico de tributos municipal', false),
('254505', 'Fiscal de Atividades Urbanas', false),
('261110', 'Assessor de imprensa', false),
('261125', 'Jornalista', false),
('261130', 'Produtor de texto', false),
('261140', 'Revisor de texto', false),
('261205', 'Bibliotecário', false),
('261305', 'Arquivista', false),
('261310', 'Museólogo', false),
('261805', 'Fotógrafo', false),
('262505', 'Ator', false),
('262830', 'Professor de dança', false),
('313120', 'Técnico de manutenção elétrica', false),
('313130', 'Técnico eletricista', false),
('313220', 'Técnico em manutenção de equipamentos de informática', false),
('313305', 'Técnico de comunicação de dados', false),
('313310', 'Técnico de rede (telecomunicações)', false),
('313315', 'Técnico de telecomunicações (telefonia)', false),
('3135D1', 'Técnico em reabilitação', false),
('314110', 'Técnico mecânico', false),
('317105', 'Programador de internet', false),
('317110', 'Programador de sistemas de informação', false),
('317120', 'Programador de multimídia', false),
('317205', 'Operador de computador (inclusive microcomputador)', false),
('317210', 'Técnico de apoio ao usuário de informática (helpdesk)', false),
('318005', 'Desenhista técnico', false),
('318105', 'Desenhista técnico (arquitetura)', false),
('318110', 'Desenhista técnico (cartografia)', false),
('318115', 'Desenhista técnico (construção civil)', false),
('318505', 'Desenhista projetista de arquitetura', false),
('318510', 'Desenhista projetista de construção civil', false),
('318705', 'Desenhista projetista de eletricidade', false),
('322205', 'Técnico de enfermagem', false),
('322215', 'Técnico de enfermagem do trabalho', false),
('322230', 'Auxiliar de enfermagem', false),
('322235', 'Auxiliar de enfermagem do trabalho', false),
('322245', 'Técnico de enfermagem da estratégia de saúde da família', false),
('322250', 'Auxiliar de enfermagem da estratégia de saúde da família', false),
('322405', 'Técnico em saúde bucal', false),
('322410', 'Protético dentário', false),
('322415', 'Auxiliar em saúde bucal', false),
('322420', 'Auxiliar de prótese dentária', false),
('322425', 'Técnico em saúde bucal da estratégia de saúde da família', false),
('322430', 'Auxiliar em saúde bucal da estratégia de saúde da família', false),
('322505', 'Técnico de ortopedia', false),
('322605', 'Técnico de imobilização ortopédica', false),
('324105', 'Técnico em métodos eletrográficos em encefalografia', false),
('324110', 'Técnico em métodos gráficos em cardiologia', false),
('324115', 'Técnico em radiologia e imagenologia', false),
('324120', 'Técnólogo em radiologia', false),
('324125', 'Tecnólogo oftálmico', false),
('324205', 'Técnico em patologia clínica', false),
('324210', 'Auxiliar técnico em patologia clínica', false),
('324220', 'Técnico em Hemoterapia', false),
('325115', 'Técnico em farmácia', false),
('325205', 'Técnico de alimentos', false),
('325210', 'Técnico em nutrição e dietética', false),
('331105', 'Professor de nível médio na educação infantil', false),
('331110', 'Auxiliar de desenvolvimento infantil', false),
('331205', 'Professor de nível médio no ensino fundamental', false),
('331305', 'Professor de nível médio no ensino profissionalizante', false),
('332105', 'Professor leigo no ensino fundamental', false),
('332205', 'Professor prático no ensino profissionalizante', false),
('333110', 'Instrutor de cursos livres', false),
('333115', 'Professores de cursos livres', false),
('334110', 'Inspetor de alunos de escola pública', false),
('334115', 'Monitor de transporte escolar', false),
('351105', 'Técnico de contabilidade', false),
('351305', 'Técnico em administração', false),
('351605', 'Técnico em segurança no trabalho', false),
('352210', 'Agente de saúde pública', false),
('354205', 'Comprador', false),
('354825', 'Cerimonialista', false),
('371105', 'Auxiliar de biblioteca', false),
('371110', 'Técnico em biblioteconomia', false),
('371210', 'Técnico em museologia', false),
('371305', 'Técnico em programação visual', false),
('373110', 'Operador de central de rádio', false),
('374105', 'Técnico em gravação de áudio', false),
('374125', 'Técnico em sonorização', false),
('374130', 'Técnico em mixagem de áudio', false),
('391110', 'Cronometrista', false),
('411010', 'Assistente administrativo', false),
('411015', 'Atendente de judiciário', false),
('411020', 'Auxiliar de judiciário', false),
('413105', 'Analista de folha de pagamento', false),
('413110', 'Auxiliar de contabilidade', false),
('414105', 'Almoxarife', false),
('422105', 'Recepcionista, em geral', false),
('422205', 'Telefonista', false),
('422220', 'Operador de rádio-chamada', false),
('513205', 'Cozinheiro geral', false),
('514225', 'Trabalhador de serviços de limpeza e conservação de áreas públicas', false),
('514230', 'Coletor de resíduos sólidos de serviços de saúde', false),
('514310', 'Auxiliar de manutenção predial', false),
('514320', 'Faxineiro', false),
('515105', 'Agente comunitário de saúde', true),
('515110', 'Atendente de enfermagem', false),
('515115', 'Parteira leiga', false),
('515120', 'Visitador sanitário', false),
('515135', 'Socorrista (exceto médicos e enfermeiros)', false),
('515140', 'Agente de Combate às Endemias', false),
('515305', 'Educador social', false),
('515310', 'Agente de ação social', false),
('515315', 'Monitor de dependente químico', false),
('515320', 'Conselheiro tutelar', false),
('515325', 'Sócioeducador', false),
('516210', 'Cuidador de idosos', false),
('516215', 'Mae social', false),
('516220', 'Cuidador em saúde', false),
('516505', 'Agente funerário', false),
('516605', 'Operador de forno (serviços funerários)', false),
('516610', 'Sepultador', false),
('517115', 'Salva-vidas', false),
('517215', 'Guarda-civil municipal', false),
('517220', 'Agente de trânsito', false),
('517310', 'Agente de segurança', false),
('517315', 'Agente de segurança penitenciária', false),
('517320', 'Vigia florestal', false),
('517330', 'Vigilante', false),
('517420', 'Vigia', false),
('519305', 'Auxiliar de veterinário', false),
('519910', 'Controlador de pragas', false),
('519940', 'Leiturista', false),
('622010', 'Jardineiro', false),
('715210', 'Pedreiro', false),
('715505', 'Carpinteiro', false),
('715705', 'Aplicador de asfalto impermeabilizante (coberturas)', false),
('716610', 'Pintor de obras', false),
('717020', 'Servente de obras', false),
('724110', 'Encanador', false),
('724440', 'Serralheiro', false),
('782320', 'Condutor de Ambulância', false),
('914405', 'Mecânico de manutenção de automóveis, motocicletas e veículos similares', false),
('914420', 'Mecânico de manutenção de tratores', false),
('914425', 'Mecânico de veículos automotores a diesel (exceto tratores)', false),
('991305', 'Funileiro de veículos (reparação)', false),
('992115', 'Borracheiro', false),
('992120', 'Lavador de peças', false)
) AS o(codigo, nome, microarea);

-- ========== Sistemas que pedem os dados da Saúde ==========
ALTER TABLE itsm.sistema ADD COLUMN exige_dados_saude bool NOT NULL DEFAULT false;
COMMENT ON COLUMN itsm.sistema.exige_dados_saude IS 'Escolhido no formulário, mostra a seção Dados da Saúde (CNS, conselho, endereço)';
UPDATE itsm.sistema SET exige_dados_saude = true
WHERE nome IN ('PEC - ESUS', 'BOLSA FAMÍLIA', 'FAA', 'E-GESTOR');

-- ========== Termo de responsabilidade ==========
ALTER TABLE itsm.formulario ADD COLUMN termo text NULL;
COMMENT ON COLUMN itsm.formulario.termo IS 'Termo que quem pede lê e aceita no envio, com a declaração de veracidade; nulo = sem termo';
ALTER TABLE itsm.formulario_resposta ADD COLUMN termo text NULL;
ALTER TABLE itsm.formulario_resposta ADD COLUMN termo_hash varchar(64) NULL;
COMMENT ON COLUMN itsm.formulario_resposta.termo IS 'Texto exato do termo aceito no envio (o do formulário pode mudar depois)';
COMMENT ON COLUMN itsm.formulario_resposta.termo_hash IS 'SHA-256 do termo aceito; a data do aceite é a do envio (criado_em)';

UPDATE itsm.formulario
SET termo = 'Este termo estabelece as responsabilidades e os compromissos do servidor público ao utilizar os sistemas corporativos, de acordo com a legislação vigente.

Ao utilizar os sistemas corporativos, o servidor público concorda em cumprir todas as leis e regulamentos aplicáveis ao uso adequado dos sistemas e à proteção de dados e informações confidenciais.

Responsabilidades do usuário:
1. Utilização adequada: usar os sistemas corporativos apenas para fins profissionais e de acordo com as políticas e diretrizes do órgão público ao qual está vinculado.
2. Proteção de dados: tomar todas as medidas necessárias para proteger os dados e as informações confidenciais sob sua responsabilidade, o que inclui manter senhas seguras, não compartilhar informações confidenciais com terceiros não autorizados e não acessar dados que não sejam pertinentes às suas funções.
3. Respeito às políticas de segurança: seguir as políticas de segurança do órgão público, como não instalar softwares não autorizados, manter o sistema operacional e os programas atualizados e não alterar ou modificar os sistemas sem autorização.
4. Uso responsável da rede: utilizar a rede corporativa de forma responsável, sem acessar conteúdos impróprios, baixar arquivos suspeitos ou usar a rede para atividades não relacionadas ao trabalho.
5. Denúncia de incidentes: ao identificar qualquer violação de segurança ou incidente nos sistemas, reportar imediatamente à área responsável para que as medidas adequadas sejam tomadas.

Responsabilidades do órgão público:
1. Treinamento: oferecer aos servidores treinamento adequado sobre o uso correto dos sistemas corporativos, suas políticas de segurança e as leis relacionadas.
2. Monitoramento: o órgão público tem o direito de monitorar o uso dos sistemas corporativos para garantir a segurança e o cumprimento das políticas estabelecidas.
3. Investimento em segurança: investir em medidas de segurança adequadas para proteger os sistemas corporativos de ameaças e ataques cibernéticos.
4. Investigação de incidentes: em caso de incidente de segurança, investigar as causas e tomar as medidas corretivas necessárias.

Sanções e penalidades:
O servidor público que descumprir este termo estará sujeito a sanções disciplinares, de acordo com as leis e os regulamentos vigentes. Em caso de violação das leis de privacidade e proteção de dados, poderá ainda ser responsabilizado civil e criminalmente.

Este termo vale por tempo indeterminado e pode ser atualizado pelo órgão público a qualquer momento. Ao utilizar os sistemas corporativos, o servidor público concorda com este termo e assume total responsabilidade pelo seu cumprimento.',
    update_time = CURRENT_TIMESTAMP
WHERE codigo IN ('1.1', '1.2', '1.3', '1.5', '1.6', '1.7')
  AND termo IS NULL;

-- ========== Menu e permissões de Ocupações (logo abaixo de Sistemas) ==========
UPDATE system_menu SET sort = sort + 1
WHERE deleted = 0
  AND parent_id = (SELECT parent_id FROM system_menu WHERE id = 51300)
  AND sort > (SELECT sort FROM system_menu WHERE id = 51300);

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted)
SELECT 51310, 'Ocupações (CBO)', '', 2, s.sort + 1, s.parent_id, 'ocupacoes', 'ep:postcard', 'itsm/ocupacao/index', 'ItsmOcupacao', 0, true, true, true, '1', '1', 0
FROM system_menu s WHERE s.id = 51300;

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted) VALUES
(51311, 'Ver ocupações',     'itsm:ocupacao:query',  3, 1, 51310, '', '', '', NULL, 0, true, true, true, '1', '1', 0),
(51312, 'Criar ocupação',    'itsm:ocupacao:create', 3, 2, 51310, '', '', '', NULL, 0, true, true, true, '1', '1', 0),
(51313, 'Editar ocupação',   'itsm:ocupacao:update', 3, 3, 51310, '', '', '', NULL, 0, true, true, true, '1', '1', 0),
(51314, 'Excluir ocupação',  'itsm:ocupacao:delete', 3, 4, 51310, '', '', '', NULL, 0, true, true, true, '1', '1', 0);

-- Quem vê os formulários vê as ocupações; quem configura os formulários mantém as ocupações
INSERT INTO system_role_menu (id, role_id, menu_id, creator, updater, deleted, tenant_id)
SELECT nextval('system_role_menu_seq'), rm.role_id, m.menu_id, '1', '1', 0, rm.tenant_id
FROM system_role_menu rm
JOIN (VALUES (51081, 51310), (51081, 51311), (51082, 51312), (51082, 51313), (51082, 51314)) AS m(origem, menu_id)
  ON m.origem = rm.menu_id
WHERE rm.deleted = 0
  AND NOT EXISTS (SELECT 1 FROM system_role_menu x WHERE x.role_id = rm.role_id AND x.menu_id = m.menu_id AND x.deleted = 0);

-- ========== Perguntas dos formulários 1.x ==========
-- Funções de apoio desta migração (removidas no fim)

-- Nomes das perguntas de uma definição
CREATE FUNCTION itsm.v128_nomes(def jsonb) RETURNS text[] LANGUAGE sql IMMUTABLE AS $f$
    SELECT COALESCE(array_agg(q->>'name'), '{}')
    FROM jsonb_array_elements(def->'secoes') s, jsonb_array_elements(s->'perguntas') q
$f$;

-- Põe as perguntas novas antes ou depois da âncora; nada muda se a âncora não existe ou se alguma nova já existe
CREATE FUNCTION itsm.v128_inserir(def jsonb, ancora text, depois bool, novas jsonb) RETURNS jsonb LANGUAGE plpgsql IMMUTABLE AS $f$
DECLARE
    nomes text[] := itsm.v128_nomes(def);
BEGIN
    IF NOT (ancora = ANY (nomes))
       OR EXISTS (SELECT 1 FROM jsonb_array_elements(novas) n WHERE n->>'name' = ANY (nomes)) THEN
        RETURN def;
    END IF;
    RETURN jsonb_set(def, '{secoes}', (
        SELECT jsonb_agg(jsonb_set(s.secao, '{perguntas}', COALESCE((
                   SELECT jsonb_agg(x.p ORDER BY q.i, x.k)
                   FROM jsonb_array_elements(s.secao->'perguntas') WITH ORDINALITY AS q(p, i)
                   CROSS JOIN LATERAL (
                       SELECT 0::int8 AS k, q.p AS p
                       UNION ALL
                       SELECT CASE WHEN depois THEN n.k ELSE n.k - 1000 END, n.p
                       FROM jsonb_array_elements(novas) WITH ORDINALITY AS n(p, k)
                       WHERE q.p->>'name' = ancora) x), '[]'::jsonb))
               ORDER BY s.j)
        FROM jsonb_array_elements(def->'secoes') WITH ORDINALITY AS s(secao, j)));
END
$f$;

-- Acrescenta uma seção no fim, se nenhuma das perguntas dela já existe
CREATE FUNCTION itsm.v128_secao(def jsonb, secao jsonb) RETURNS jsonb LANGUAGE sql IMMUTABLE AS $f$
    SELECT CASE
        WHEN EXISTS (SELECT 1 FROM jsonb_array_elements(secao->'perguntas') n WHERE n->>'name' = ANY (itsm.v128_nomes(def)))
            THEN def
        ELSE jsonb_set(def, '{secoes}', (def->'secoes') || jsonb_build_array(secao))
    END
$f$;

-- Troca cada pergunta pelo resultado de uma expressão sobre ela (sem perder a ordem)
-- (cargo → ocupação; perfil de referência passa a depender de "tem referência")
UPDATE itsm.formulario f
SET definicao = jsonb_set(f.definicao::jsonb, '{secoes}', (
        SELECT jsonb_agg(
                   jsonb_set(s.secao, '{perguntas}', COALESCE((
                       SELECT jsonb_agg(CASE
                           WHEN q.p->>'name' = 'cbo' AND q.p->>'type' = 'text'
                               THEN q.p || jsonb_build_object('type', 'ocupacao',
                                       'label', CASE q.p->>'label'
                                                    WHEN 'CBO/Cargo' THEN 'Cargo / ocupação (CBO)'
                                                    WHEN 'CBO/Cargo atualizado' THEN 'Cargo / ocupação (CBO) atualizado'
                                                    WHEN 'CBO/Cargo (no novo setor)' THEN 'Cargo / ocupação (CBO) no novo setor'
                                                    ELSE q.p->>'label' END,
                                       'ajuda', 'Procure pelo nome ou pelo código da CBO. Se não estiver na lista, procure a TI.')
                           ELSE q.p END ORDER BY q.i)
                       FROM jsonb_array_elements(s.secao->'perguntas') WITH ORDINALITY AS q(p, i)), '[]'::jsonb))
                   ORDER BY s.j)
        FROM jsonb_array_elements(f.definicao::jsonb->'secoes') WITH ORDINALITY AS s(secao, j)))::text,
    update_time = CURRENT_TIMESTAMP
WHERE f.codigo ~ '^1\.[0-9]+$'
  AND jsonb_typeof(f.definicao::jsonb->'secoes') = 'array';

-- ----- Estágio: em 1.1 depois de "é estagiário?"; em 1.3 a pergunta e os dados entram depois do superior -----
UPDATE itsm.formulario
SET definicao = itsm.v128_inserir(definicao::jsonb, 'usuario_estagiario', true, $j$[
  {"name": "supervisor_estagio", "label": "Supervisor(a) do estágio", "type": "text", "required": true, "values": null, "regex": null,
   "visivelSe": [{"campo": "usuario_estagiario", "valores": ["sim", "Sim"]}]},
  {"name": "nivel_estagio", "label": "Nível do curso do estágio", "type": "radios", "required": true, "values": ["Superior", "Técnico", "Médio"], "regex": null,
   "visivelSe": [{"campo": "usuario_estagiario", "valores": ["sim", "Sim"]}]},
  {"name": "inicio_estagio", "label": "Início do estágio", "type": "date", "required": true, "values": null, "regex": null,
   "visivelSe": [{"campo": "usuario_estagiario", "valores": ["sim", "Sim"]}]},
  {"name": "fim_estagio", "label": "Fim do estágio", "type": "date", "required": true, "values": null, "regex": null,
   "ajuda": "A conta de estagiário é revista ao fim do contrato.",
   "visivelSe": [{"campo": "usuario_estagiario", "valores": ["sim", "Sim"]}]},
  {"name": "instituicao_ensino", "label": "Instituição de ensino", "type": "text", "required": false, "values": null, "regex": null,
   "visivelSe": [{"campo": "usuario_estagiario", "valores": ["sim", "Sim"]}]}
]$j$::jsonb)::text,
    update_time = CURRENT_TIMESTAMP
WHERE codigo = '1.1';

UPDATE itsm.formulario
SET definicao = itsm.v128_inserir(definicao::jsonb, 'email_superior', true, $j$[
  {"name": "usuario_estagiario", "label": "O colaborador é estagiário?", "type": "radios", "required": true, "values": ["nao", "sim"], "regex": null},
  {"name": "supervisor_estagio", "label": "Supervisor(a) do estágio", "type": "text", "required": true, "values": null, "regex": null,
   "visivelSe": [{"campo": "usuario_estagiario", "valores": ["sim", "Sim"]}]},
  {"name": "nivel_estagio", "label": "Nível do curso do estágio", "type": "radios", "required": true, "values": ["Superior", "Técnico", "Médio"], "regex": null,
   "visivelSe": [{"campo": "usuario_estagiario", "valores": ["sim", "Sim"]}]},
  {"name": "inicio_estagio", "label": "Início do estágio", "type": "date", "required": true, "values": null, "regex": null,
   "visivelSe": [{"campo": "usuario_estagiario", "valores": ["sim", "Sim"]}]},
  {"name": "fim_estagio", "label": "Fim do estágio", "type": "date", "required": true, "values": null, "regex": null,
   "ajuda": "A conta de estagiário é revista ao fim do contrato.",
   "visivelSe": [{"campo": "usuario_estagiario", "valores": ["sim", "Sim"]}]},
  {"name": "instituicao_ensino", "label": "Instituição de ensino", "type": "text", "required": false, "values": null, "regex": null,
   "visivelSe": [{"campo": "usuario_estagiario", "valores": ["sim", "Sim"]}]}
]$j$::jsonb)::text,
    update_time = CURRENT_TIMESTAMP
WHERE codigo = '1.3';

-- ----- Usuário de referência opcional (1.1, 1.3, 1.7) -----
-- a pergunta "tem referência?" entra antes; sem referência, a pessoa descreve os acessos e declara ciência
UPDATE itsm.formulario
SET definicao = itsm.v128_inserir(definicao::jsonb, 'perfil_referencia', false, jsonb_build_array(jsonb_build_object(
        'name', 'tem_referencia',
        'label', CASE codigo WHEN '1.7' THEN 'Há um colega do novo setor com os mesmos acessos para servir de referência?'
                             ELSE 'Há um colega com os mesmos acessos para servir de referência?' END,
        'type', 'radios', 'required', true, 'values', jsonb_build_array('Sim', 'Não'), 'regex', NULL,
        'ajuda', 'Com referência, a conta recebe automaticamente os mesmos grupos e pastas do colega. '
                 || 'Sem referência, a TI configura à mão e o pedido pode demorar mais.')))::text,
    update_time = CURRENT_TIMESTAMP
WHERE codigo IN ('1.1', '1.3', '1.7');

UPDATE itsm.formulario
SET definicao = itsm.v128_inserir(definicao::jsonb, 'perfil_referencia', true, $j$[
  {"name": "acessos_desejados", "label": "Descreva os acessos necessários (pastas, sistemas, grupos, impressoras)", "type": "textarea",
   "required": true, "values": null, "regex": null,
   "visivelSe": [{"campo": "tem_referencia", "valores": ["Não"]}]},
  {"name": "ciencia_sem_referencia", "label": "Sem usuário de referência, a conta será configurada manualmente pela TI e o atendimento pode demorar mais.",
   "type": "radios", "required": true, "values": ["Estou ciente"], "regex": null,
   "visivelSe": [{"campo": "tem_referencia", "valores": ["Não"]}]}
]$j$::jsonb)::text,
    update_time = CURRENT_TIMESTAMP
WHERE codigo IN ('1.1', '1.3', '1.7');

-- perfil_referencia só aparece com "Sim" (onde a pergunta "tem referência?" entrou e ela ainda não tem condição)
UPDATE itsm.formulario f
SET definicao = jsonb_set(f.definicao::jsonb, '{secoes}', (
        SELECT jsonb_agg(
                   jsonb_set(s.secao, '{perguntas}', COALESCE((
                       SELECT jsonb_agg(CASE
                           WHEN q.p->>'name' = 'perfil_referencia'
                                AND COALESCE(jsonb_array_length(NULLIF(q.p->'visivelSe', 'null'::jsonb)), 0) = 0
                               THEN q.p || jsonb_build_object('visivelSe',
                                       jsonb_build_array(jsonb_build_object('campo', 'tem_referencia', 'valores', jsonb_build_array('Sim'))))
                           ELSE q.p END ORDER BY q.i)
                       FROM jsonb_array_elements(s.secao->'perguntas') WITH ORDINALITY AS q(p, i)), '[]'::jsonb))
                   ORDER BY s.j)
        FROM jsonb_array_elements(f.definicao::jsonb->'secoes') WITH ORDINALITY AS s(secao, j)))::text,
    update_time = CURRENT_TIMESTAMP
WHERE f.codigo IN ('1.1', '1.3', '1.7')
  AND 'tem_referencia' = ANY (itsm.v128_nomes(f.definicao::jsonb));

-- ----- Dados da Saúde (1.1 e 1.3), quando o sistema escolhido pede -----
UPDATE itsm.formulario
SET definicao = itsm.v128_secao(definicao::jsonb, $j$
{"nome": "Dados da Saúde", "perguntas": [
  {"name": "cns", "label": "CNS (Cartão Nacional de Saúde)", "type": "cns", "required": true, "values": null, "regex": null,
   "ajuda": "O sistema escolhido é da Saúde e exige os dados desta seção.",
   "visivelSe": [{"campo": "qual_sistema", "valores": ["dados_saude"]}]},
  {"name": "sexo", "label": "Sexo", "type": "radios", "required": true, "values": ["Feminino", "Masculino"], "regex": null,
   "visivelSe": [{"campo": "qual_sistema", "valores": ["dados_saude"]}]},
  {"name": "tem_conselho", "label": "Possui registro em conselho de classe?", "type": "radios", "required": true, "values": ["Sim", "Não"], "regex": null,
   "visivelSe": [{"campo": "qual_sistema", "valores": ["dados_saude"]}]},
  {"name": "conselho_classe", "label": "Conselho de classe (ex.: CRM, COREN, CRO)", "type": "text", "required": true, "values": null, "regex": null,
   "visivelSe": [{"campo": "qual_sistema", "valores": ["dados_saude"]}, {"campo": "tem_conselho", "valores": ["Sim"]}]},
  {"name": "conselho_uf", "label": "Estado emissor do registro", "type": "select", "required": true,
   "values": ["AC", "AL", "AP", "AM", "BA", "CE", "DF", "ES", "GO", "MA", "MT", "MS", "MG", "PA", "PB", "PR", "PE", "PI", "RJ", "RN", "RS", "RO", "RR", "SC", "SP", "SE", "TO"],
   "regex": null,
   "visivelSe": [{"campo": "qual_sistema", "valores": ["dados_saude"]}, {"campo": "tem_conselho", "valores": ["Sim"]}]},
  {"name": "conselho_registro", "label": "Número do registro no conselho", "type": "text", "required": true, "values": null, "regex": null,
   "visivelSe": [{"campo": "qual_sistema", "valores": ["dados_saude"]}, {"campo": "tem_conselho", "valores": ["Sim"]}]},
  {"name": "micro_area", "label": "Microárea", "type": "regex", "required": true, "values": null, "regex": "/^[0-9]{1,18}$/",
   "ajuda": "Só números.",
   "visivelSe": [{"campo": "qual_sistema", "valores": ["dados_saude"]}, {"campo": "cbo", "valores": ["microarea"]}]},
  {"name": "mais_medicos", "label": "Pertence ao programa Mais Médicos?", "type": "radios", "required": false, "values": ["Sim", "Não"], "regex": null,
   "visivelSe": [{"campo": "qual_sistema", "valores": ["dados_saude"]}]},
  {"name": "cep", "label": "CEP do endereço residencial", "type": "regex", "required": true, "values": null, "regex": "/^[0-9]{8}$/",
   "ajuda": "Só os 8 números.",
   "visivelSe": [{"campo": "qual_sistema", "valores": ["dados_saude"]}]},
  {"name": "logradouro", "label": "Endereço (rua, avenida)", "type": "text", "required": true, "values": null, "regex": null,
   "visivelSe": [{"campo": "qual_sistema", "valores": ["dados_saude"]}]},
  {"name": "numero", "label": "Número", "type": "text", "required": true, "values": null, "regex": null,
   "visivelSe": [{"campo": "qual_sistema", "valores": ["dados_saude"]}]},
  {"name": "complemento", "label": "Complemento", "type": "text", "required": false, "values": null, "regex": null,
   "visivelSe": [{"campo": "qual_sistema", "valores": ["dados_saude"]}]},
  {"name": "bairro", "label": "Bairro", "type": "text", "required": true, "values": null, "regex": null,
   "visivelSe": [{"campo": "qual_sistema", "valores": ["dados_saude"]}]},
  {"name": "cidade", "label": "Cidade", "type": "text", "required": true, "values": null, "regex": null,
   "visivelSe": [{"campo": "qual_sistema", "valores": ["dados_saude"]}]},
  {"name": "uf", "label": "UF", "type": "select", "required": true,
   "values": ["AC", "AL", "AP", "AM", "BA", "CE", "DF", "ES", "GO", "MA", "MT", "MS", "MG", "PA", "PB", "PR", "PE", "PI", "RJ", "RN", "RS", "RO", "RR", "SC", "SP", "SE", "TO"],
   "regex": null,
   "visivelSe": [{"campo": "qual_sistema", "valores": ["dados_saude"]}]}
]}$j$::jsonb)::text,
    update_time = CURRENT_TIMESTAMP
WHERE codigo IN ('1.1', '1.3')
  AND 'qual_sistema' = ANY (itsm.v128_nomes(definicao::jsonb));

DROP FUNCTION itsm.v128_secao(jsonb, jsonb);
DROP FUNCTION itsm.v128_inserir(jsonb, text, bool, jsonb);
DROP FUNCTION itsm.v128_nomes(jsonb);

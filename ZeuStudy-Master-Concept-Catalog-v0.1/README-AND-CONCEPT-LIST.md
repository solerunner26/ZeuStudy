# ZeuStudy Master Concept Catalog v0.1

**487 catalog entries. Draft for scope approval; not a published curriculum.**

This is a single exam-neutral catalog. A row is a concept candidate, a dated content feed, or an explicit extension. Some grouped rows must be split or linked before generation. No quizzes, practice banks or mocks are included.

## How Claude should use it
- Read `MASTER-CONCEPTS.csv` first. Each proposed concept has a stable draft ID. Do not reorder or regenerate assigned IDs once approved.
- `EXAM-FILTER-CANDIDATES.csv` is a separate many-to-many mapping from exam and stage to the same IDs. **Candidate is not confirmed.** Verify each link against the indicated cycle and actual syllabus scope before enabling it for students. For broad bank sections, narrow lesson breakdowns are editorial proposals, not claims that notices list those topics. No previous-year-paper audit was completed here.
- Where an official notice is broad, map the official section first and mark specific lesson entries as inferred, sample-supported or optional only after checking the evidence. A missing candidate tag does not prove exclusion.
- A single canonical lesson is used for every matching exam. Exam mapping determines whether it is shown and at what depth. Example: percentage increase is shared, not authored separately for SSC and banking. Put specialist depth (e.g. Bayes or formal inference) into extensions linked to the foundation; merge overlapping objectives rather than republishing the same lesson.
- Current-affairs rows are update feeds, not evergreen lessons. Date and source each update separately. Economics facts and financial concepts can be evergreen, but changing thresholds and policy details are versioned.
- Initial filter anchors: SSC CGL, IBPS PO/CSA, SBI Junior Associate and RRB NTPC Undergraduate. Not a claim of exhaustive coverage for every Indian exam. Verify SBI PO, other SSC/Railway streams, state-specific exams, languages, and technical/specialist papers as separate exam profiles before enabling their filters. Use the Constitution amendment route for genuine syllabus additions.
- No item is approved for bulk generation or production publishing by this file alone. Final lesson counts and cost depend on approved scope and level of decomposition.

## Official filter anchors
- [SSC-CGL-2026](https://ssc.gov.in/api/attachment/uploads/masterData/NoticeBoards/Notice_of_adv_cgl_2026.pdf)
- [IBPS-PO-XVI](https://ibps.in/index.php/management-trainees-xvi/)
- [IBPS-CSA-XVI](https://www.ibps.in/index.php/clerical-cadre-xvi/)
- [SBI-JA-2026-27](https://sbi.bank.in/webfiles/uploads/files_2627/11/SBI_Junior_Associates_Mains_IH_Eng_2026_27_17.pdf)
- [RRB-NTPC-UG-CEN-07-2025](https://www.rrbcdg.gov.in/uploads/2025/07-NTPCUG/072025NTPCUG-CEN.pdf)

## Maths / Quant (110)

### Number foundations
- `Q-001` Place value and number lines
- `Q-002` Whole numbers and integers
- `Q-003` Order of operations
- `Q-004` Factors and multiples
- `Q-005` Prime factorization
- `Q-006` Divisibility tests
- `Q-007` HCF and LCM
- `Q-008` Remainders and modular intuition
- `Q-009` Last digit and cyclicity
- `Q-010` Fractions and equivalent fractions
- `Q-011` Decimal notation and operations
- `Q-012` Fraction–decimal conversion
- `Q-013` Recurring decimals
- `Q-014` Squares and square roots
- `Q-015` Powers and exponent laws
- `Q-016` Cubes and cube roots
- `Q-017` Surds and rationalization
- `Q-018` Approximation and rounding

### Proportional arithmetic
- `Q-019` Ratios and equivalent ratios
- `Q-020` Direct and inverse proportion
- `Q-021` Unitary method and unit rate
- `Q-022` Percentage meaning and conversions
- `Q-023` Percentage of a quantity
- `Q-024` Finding the original base
- `Q-025` Percentage increase and decrease
- `Q-026` Successive percentage change
- `Q-027` Percentage points versus percent change
- `Q-028` Comparing populations and quantities
- `Q-029` Simple averages
- `Q-030` Weighted averages
- `Q-031` Changes to an average
- `Q-032` Age relationships
- `Q-033` Partnership and capital-time shares
- `Q-034` Mixture concentration
- `Q-035` Alligation
- `Q-036` Replacement and dilution

### Commercial arithmetic
- `Q-037` Cost price and selling price
- `Q-038` Profit and loss percentage
- `Q-039` Marked price and discount
- `Q-040` Successive discounts
- `Q-041` Simple interest
- `Q-042` Compound interest and compounding frequency
- `Q-043` Comparing simple and compound interest
- `Q-044` Depreciation and growth
- `Q-045` Installment problems and present-value intuition

### Work and motion
- `Q-046` Work rates and efficiency
- `Q-047` Combined work
- `Q-048` Work and wages
- `Q-049` Pipes and cisterns
- `Q-050` Speed distance and time
- `Q-051` Average speed
- `Q-052` Relative speed
- `Q-053` Train crossing
- `Q-054` Boats and streams
- `Q-055` Races and circular tracks

### Algebra
- `Q-056` Expressions and substitution
- `Q-057` Linear equations in one variable
- `Q-058` Simultaneous linear equations
- `Q-059` Graphs of linear equations
- `Q-060` Algebraic identities and factorization
- `Q-061` Quadratic equations and roots
- `Q-062` Comparing roots and quantities
- `Q-063` Inequalities
- `Q-064` Arithmetic progressions
- `Q-065` Geometric progressions

### Geometry
- `Q-066` Lines and angle relationships
- `Q-067` Triangles and angle properties
- `Q-068` Congruence
- `Q-069` Similarity and scale
- `Q-070` Pythagoras theorem
- `Q-071` Median altitude and angle bisector
- `Q-072` Centroid incenter circumcenter and orthocenter
- `Q-073` Quadrilaterals and their properties
- `Q-074` Regular polygons
- `Q-075` Circle arc chord and sector
- `Q-076` Angles subtended by chords
- `Q-077` Cyclic quadrilaterals
- `Q-078` Tangents to a circle
- `Q-079` Common tangents

### Mensuration
- `Q-080` Perimeter and area of triangles and quadrilaterals
- `Q-081` Regular polygon area
- `Q-082` Circle circumference and area
- `Q-083` Arc length and sector area
- `Q-084` Composite plane figures
- `Q-085` Cuboid and cube
- `Q-086` Right prisms
- `Q-087` Right circular cylinder
- `Q-088` Right circular cone
- `Q-089` Sphere and hemisphere
- `Q-090` Right pyramids with triangular or square bases
- `Q-091` Surface area versus volume
- `Q-092` Scaling and unit conversion

### Trigonometry
- `Q-093` Degree and radian measures
- `Q-094` Trigonometric ratios
- `Q-095` Standard angle values
- `Q-096` Complementary angles
- `Q-097` Basic trigonometric identities
- `Q-098` Heights and distances

### Elementary statistics and probability
- `Q-099` Mean median and mode
- `Q-100` Range variance and standard deviation
- `Q-101` Counting principle
- `Q-102` Permutations and combinations
- `Q-103` Sample spaces and events
- `Q-104` Probability and complements
- `Q-105` Mutually exclusive versus independent events
- `Q-106` With versus without replacement
- `Q-107` Conditional probability basics

### Arithmetic extensions
- `Q-108` Digit and number relationship problems
- `Q-109` Unit conversions and dimensional consistency
- `Q-110` Successive ratio changes

## Data Interpretation (22)

### Reading representations
- `D-001` Tables and row-column totals
- `D-002` Bar and stacked bar charts
- `D-003` Line charts and trends
- `D-004` Pie charts and shares
- `D-005` Histograms and class intervals
- `D-006` Frequency polygons
- `D-007` Scatter plots and association
- `D-008` Pictographs and infographic legends
- `D-009` Mixed source sets
- `D-010` Caselet data without a chart
- `D-011` Incomplete tables and missing values

### Drawing quantitative conclusions
- `D-012` Units scales and baselines
- `D-013` Absolute versus relative comparisons
- `D-014` Ratios and percent shares in data
- `D-015` Growth and change across periods
- `D-016` Weighted averages from data
- `D-017` Aggregation and disaggregation
- `D-018` Index values and base periods
- `D-019` Rank and compare across groups
- `D-020` Estimating from a chart
- `D-021` Insufficient or inconsistent data
- `D-022` Misleading axes and chart interpretation

## Reasoning (52)

### Classification and patterns
- `R-001` Semantic analogies
- `R-002` Number and symbol analogies
- `R-003` Figural analogies
- `R-004` Semantic classification
- `R-005` Number and symbol classification
- `R-006` Figural classification
- `R-007` Number series
- `R-008` Alphabet and word series
- `R-009` Figural series
- `R-010` Missing terms and trends
- `R-011` Word building
- `R-012` Dictionary order
- `R-013` Coding and decoding
- `R-014` Symbol substitution and operations

### Relationships and constraints
- `R-015` Directions and displacement
- `R-016` Map reasoning
- `R-017` Blood relations and family trees
- `R-018` Order and ranking
- `R-019` Linear seating
- `R-020` Circular seating
- `R-021` Parallel rows and facing directions
- `R-022` Floor and building puzzles
- `R-023` Box and stack puzzles
- `R-024` Calendar and scheduling puzzles
- `R-025` Grouping and assignment puzzles
- `R-026` Input-output sequences
- `R-027` Clocks and calendars

### Deduction and judgment
- `R-028` Sets and Venn diagrams
- `R-029` Syllogisms
- `R-030` Coded inequalities
- `R-031` Statements and conclusions
- `R-032` Assumptions
- `R-033` Inference versus conclusion
- `R-034` Strong and weak arguments
- `R-035` Course of action
- `R-036` Cause versus effect
- `R-037` Decision making
- `R-038` Data sufficiency
- `R-039` Problem solving and critical thinking
- `R-040` Social and emotional reasoning

### Spatial reasoning
- `R-041` Mirror and water images
- `R-042` Paper folding and cutting
- `R-043` Punched-hole patterns
- `R-044` Embedded figures
- `R-045` Figure completion
- `R-046` Figure counting
- `R-047` Rotation and spatial orientation
- `R-048` Cubes and dice
- `R-049` Nets and unfolding

### Additional reasoning patterns
- `R-050` Alphanumeric sequences
- `R-051` Jumbled words and ordering
- `R-052` Analytical grouping matrices

## English (52)

### Grammar
- `E-001` Parts of speech
- `E-002` Nouns and countability
- `E-003` Pronouns and reference
- `E-004` Articles and determiners
- `E-005` Adjectives and comparison
- `E-006` Adverbs and placement
- `E-007` Prepositions
- `E-008` Conjunctions and connectors
- `E-009` Verb forms and auxiliaries
- `E-010` Tense and aspect
- `E-011` Subject–verb agreement
- `E-012` Modals
- `E-013` Gerunds infinitives and participles
- `E-014` Phrases and clauses
- `E-015` Conditionals
- `E-016` Parallelism
- `E-017` Modifiers
- `E-018` Negation and question forms
- `E-019` Active and passive voice
- `E-020` Direct and indirect speech
- `E-021` Punctuation and mechanics

### Vocabulary and usage
- `E-022` Roots prefixes and suffixes
- `E-023` Word families
- `E-024` Synonyms
- `E-025` Antonyms
- `E-026` Homonyms and homophones
- `E-027` Confusable words
- `E-028` Spelling
- `E-029` Idioms and phrases
- `E-030` Phrasal verbs
- `E-031` Collocations
- `E-032` One-word substitution
- `E-033` Word meaning in context
- `E-034` Register and tone

### Reading and editing
- `E-035` Sentence error detection
- `E-036` Sentence improvement
- `E-037` Single and multiple blanks
- `E-038` Cloze passages
- `E-039` Sentence and paragraph ordering
- `E-040` Main idea and title
- `E-041` Supporting details
- `E-042` Inference and implication
- `E-043` Author purpose and tone
- `E-044` Fact versus opinion
- `E-045` Reference and cohesion
- `E-046` Argument structure
- `E-047` Editorial and report comprehension
- `E-048` Vocabulary in passages

### Written expression
- `E-049` Paragraph structure
- `E-050` Summary and précis skills
- `E-051` Essay structure and argument
- `E-052` Grammar and coherence editing

## General Knowledge (122)

### Ancient and medieval India
- `K-001` Prehistory and early settlements
- `K-002` Indus Valley civilization
- `K-003` Vedic society and polity
- `K-004` Mahajanapadas and Magadha
- `K-005` Buddhism and Jainism
- `K-006` Mauryan state and Ashoka
- `K-007` Post-Mauryan kingdoms
- `K-008` Guptas
- `K-009` Sangam age
- `K-010` South Indian dynasties
- `K-011` Delhi Sultanate
- `K-012` Vijayanagara and Bahmani kingdoms
- `K-013` Mughal polity and administration
- `K-014` Marathas and regional powers
- `K-015` Bhakti and Sufi movements

### Modern India
- `K-016` European trading companies
- `K-017` Expansion of Company rule
- `K-018` Colonial administration and revenue
- `K-019` Revolt of 1857
- `K-020` Social and religious reform movements
- `K-021` Early nationalism and Congress
- `K-022` Swadeshi and revolutionary movements
- `K-023` Gandhian movements
- `K-024` Constitutional developments under British rule
- `K-025` Freedom struggle and independence
- `K-026` Partition and integration of princely states

### Art and culture
- `K-027` Architectural styles and monument geography
- `K-028` Sculpture iconography and painting traditions
- `K-029` Classical dances
- `K-030` Folk dances and traditions
- `K-031` Classical music and instruments
- `K-032` Literature and languages
- `K-033` Festivals and cultural institutions
- `K-034` Heritage sites and conservation basics

### Geography
- `K-035` Earth structure and plate movement
- `K-036` Latitude longitude and time zones
- `K-037` Maps and scales
- `K-038` Weather and climate
- `K-039` Atmospheric circulation
- `K-040` Oceans and currents
- `K-041` World continents and regions
- `K-042` Neighbouring countries and physical features
- `K-043` Indian physiographic divisions
- `K-044` Rivers drainage and water resources
- `K-045` Indian monsoon
- `K-046` Soils and agriculture
- `K-047` Minerals and energy
- `K-048` Natural vegetation and biodiversity regions
- `K-049` Population settlement and migration
- `K-050` Transport and economic geography

### Polity and governance
- `K-051` Constitution making and Preamble
- `K-052` Citizenship
- `K-053` Fundamental Rights
- `K-054` Directive Principles
- `K-055` Fundamental Duties
- `K-056` Union executive
- `K-057` Parliament and lawmaking
- `K-058` Judiciary and judicial review
- `K-059` State executive and legislature
- `K-060` Federalism and Centre–State relations
- `K-061` Local government and Panchayati Raj
- `K-062` Elections and Election Commission
- `K-063` Constitutional and statutory bodies
- `K-064` Emergency provisions
- `K-065` Constitutional amendments
- `K-066` Public accountability and audit

### Economics foundations
- `K-067` Scarcity and opportunity cost
- `K-068` Demand supply and price
- `K-069` Market structures
- `K-070` Production factors and sectors
- `K-071` GDP and national income
- `K-072` Inflation and price indices
- `K-073` Poverty and unemployment
- `K-074` Budgets taxation and public spending
- `K-075` Fiscal and monetary policy
- `K-076` Money and credit
- `K-077` Balance of payments and exchange rates
- `K-078` Indian economic reforms
- `K-079` Agriculture industry and services
- `K-080` Infrastructure and development indicators

### Physics and chemistry
- `K-081` Units and measurement
- `K-082` Motion and forces
- `K-083` Work power and energy
- `K-084` Gravitation and pressure
- `K-085` Heat and temperature
- `K-086` Sound and waves
- `K-087` Light reflection and refraction
- `K-088` Electric circuits and power
- `K-089` Magnetism
- `K-090` States of matter
- `K-091` Atoms elements and compounds
- `K-092` Periodic table basics
- `K-093` Chemical reactions
- `K-094` Acids bases and salts
- `K-095` Metals and non-metals
- `K-096` Carbon compounds and everyday chemistry

### Biology and environment
- `K-097` Cells and tissues
- `K-098` Nutrition and digestion
- `K-099` Respiration and circulation
- `K-100` Excretion and coordination
- `K-101` Reproduction and heredity
- `K-102` Plant photosynthesis and transport
- `K-103` Microorganisms
- `K-104` Disease immunity and public health
- `K-105` Ecosystems and food chains
- `K-106` Biodiversity and conservation
- `K-107` Air water and soil pollution
- `K-108` Climate change and resource management
- `K-109` Scientific institutions and research literacy

### Static reference literacy
- `K-110` International organizations and their roles
- `K-111` National institutions and their roles
- `K-112` Sports formats and major events
- `K-113` Awards and honours categories
- `K-114` Books authors and genres
- `K-115` Major infrastructure institutions and networks

### Additional static reference
- `K-116` Indian states union territories and administrative geography
- `K-117` World and Indian notable personalities
- `K-118` Common institutions and abbreviations
- `K-119` Indian space and nuclear programmes
- `K-120` Indian public sector and transport institutions
- `K-121` National parks and protected areas
- `K-122` Flora fauna and biogeographic regions

## General Awareness (41)

### Banking foundations
- `A-001` Banking system and bank types
- `A-002` RBI and its functions
- `A-003` Monetary policy instruments and transmission
- `A-004` Commercial banking products
- `A-005` Deposits and interest
- `A-006` Loans credit appraisal and collateral
- `A-007` NPAs and provisioning concepts
- `A-008` Priority sector lending
- `A-009` Financial inclusion
- `A-010` NBFCs and microfinance
- `A-011` Deposit insurance
- `A-012` Negotiable instruments and cheques
- `A-013` KYC AML and customer due diligence concepts
- `A-014` Customer protection and grievance redressal

### Financial and payments literacy
- `A-015` Financial markets and instruments
- `A-016` Money markets versus capital markets
- `A-017` Bonds and yields
- `A-018` Mutual funds and risk
- `A-019` Insurance and pensions
- `A-020` Banking regulators and institutions
- `A-021` Electronic fund transfers
- `A-022` UPI and payment rails
- `A-023` Digital wallets and cards
- `A-024` Digital banking safety
- `A-025` Financial statements basics
- `A-026` Reading an RBI circular and effective date
- `A-027` Economic Survey and Union Budget reading
- `A-028` Interpreting economy indicators

### Dated awareness feeds
- `A-029` National policy and legislation developments
- `A-030` Government schemes and eligibility changes
- `A-031` International affairs and organizations updates
- `A-032` Economic and market developments
- `A-033` RBI regulatory and policy updates
- `A-034` Banking and financial industry updates
- `A-035` Union and state budget developments
- `A-036` Science technology and space developments
- `A-037` Environment and climate developments
- `A-038` Sports results and appointments
- `A-039` Awards and books updates
- `A-040` Reports indexes and rankings
- `A-041` State and regional developments

## Computer Awareness (47)

### Computer fundamentals
- `C-001` Computer organization and data flow
- `C-002` CPU and instruction cycle
- `C-003` Input and output devices
- `C-004` Ports and peripherals
- `C-005` Bits bytes and storage units
- `C-006` Memory hierarchy
- `C-007` Registers and cache
- `C-008` RAM and ROM
- `C-009` Secondary storage
- `C-010` Backups and restore concepts
- `C-011` Binary and decimal representation
- `C-012` Octal and hexadecimal basics
- `C-013` Number-base conversions
- `C-014` Character encoding basics
- `C-015` Computer generations and types

### Operating systems and productivity
- `C-016` System versus application software
- `C-017` Operating system responsibilities
- `C-018` Files folders and extensions
- `C-019` Windows File Explorer
- `C-020` Keyboard shortcuts and clipboard
- `C-021` Installing and updating software
- `C-022` Word processing and formatting
- `C-023` Tables and page layout
- `C-024` Mail merge
- `C-025` Spreadsheet cells and ranges
- `C-026` Relative and absolute references
- `C-027` Basic spreadsheet formulas
- `C-028` Sorting filtering and spreadsheet charts
- `C-029` Presentation slides and layouts
- `C-030` Export printing and file formats

### Internet networks and safety
- `C-031` LAN WAN and network devices
- `C-032` Internet versus web
- `C-033` Browsers search and URLs
- `C-034` IP address and domain name basics
- `C-035` HTTP and HTTPS concepts
- `C-036` Email addressing and attachments
- `C-037` Email sending and management
- `C-038` Cloud storage and collaboration
- `C-039` Malware and phishing recognition
- `C-040` Passwords and multifactor authentication
- `C-041` Antivirus firewalls and updates
- `C-042` Backup and safe recovery
- `C-043` Digital privacy and basic security hygiene

### Optional future extensions
- `C-044` Database tables and keys
- `C-045` Basic algorithms and flowcharts
- `C-046` Programming language concepts
- `C-047` Digital government services and electronic signatures

## Post-specific extensions (41)

### SSC post-specific statistics
- `X-001` Data collection and presentation
- `X-002` Measures of dispersion
- `X-003` Moments skewness and kurtosis
- `X-004` Correlation and simple regression
- `X-005` Rank correlation and association of attributes
- `X-006` Multiple and partial correlation
- `X-007` Conditional probability and Bayes theorem
- `X-008` Random variables and expectation
- `X-009` Binomial and Poisson distributions
- `X-010` Normal and exponential distributions
- `X-011` Joint discrete distributions
- `X-012` Sampling methods and sampling errors
- `X-013` Sampling distributions and sample size
- `X-014` Point and interval estimation
- `X-015` Methods and quality of estimators
- `X-016` Hypothesis testing and confidence intervals
- `X-017` Z t chi-square and F tests
- `X-018` One-way and two-way ANOVA
- `X-019` Time series trend and seasonality
- `X-020` Index numbers construction and uses

### SSC post-specific finance and economics
- `X-021` Accounting principles and concepts
- `X-022` Double entry and books of original entry
- `X-023` Journal ledger and trial balance
- `X-024` Bank reconciliation
- `X-025` Rectification of errors
- `X-026` Manufacturing trading and profit-and-loss accounts
- `X-027` Appropriation accounts and balance sheet
- `X-028` Capital versus revenue expenditure
- `X-029` Depreciation accounting
- `X-030` Inventory valuation
- `X-031` Nonprofit organization accounts
- `X-032` Bills of exchange and self-balancing ledgers
- `X-033` Production possibility curve
- `X-034` Elasticity and consumer behaviour
- `X-035` Production costs and returns to scale
- `X-036` Market structures and price determination
- `X-037` CAG and Finance Commission roles
- `X-038` Economic reforms and sectoral change
- `X-039` Fiscal deficits and FRBM
- `X-040` Balance of payments and banking governance
- `X-041` IT in governance

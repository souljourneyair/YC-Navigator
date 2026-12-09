# AIP Parser — план работ

## Цель

Добавить в YC Navigator отдельный раздел **«AIP Parser»** для просмотра аэронавигационной публикации CAICA:
https://www.caica.ru/ANI_Official/Aip/html/eng.htm

Это встроенный браузер структуры AIP для навигации по сайту и открытия отдельных HTML-страниц и PDF. Пользователь перемещается по разделам сайта внутри приложения и открывает выбранное содержимое, не покидая YC Navigator.

## Согласованный пользовательский сценарий

- В главном меню приложения появляется пункт **AIP Parser**.
- При открытии показывается отдельное рабочее пространство, визуально согласованное с разделом «Документы».
- В верхней левой части находится кнопка **«Меню»**.
- По нажатию слева выдвигается боковая панель с деревом разделов CAICA.
- Структура меню загружается/строится на основе реальной структуры сайта, а не поддерживается вручную как статический список.
- Пользователь раскрывает разделы и выбирает страницу или документ.
- Выбранное содержимое отображается справа/в основной области просмотра.
- HTML-страницы и PDF открываются внутри приложения, насколько это позволяет фактическая структура сайта и Android WebView/PDF-рендеринг.

## Этапы реализации

### Этап 0. Исследование источника
- [x] Исследовать страницу входа `eng.htm`, её фреймы/вложенные страницы и фактическую структуру ссылок.
- [x] Открывать точный frameset URL пользователя и извлекать фактическое дерево навигации из доступных same-origin фреймов; сохранять вложенность HTML-списков.
- [ ] Проверить доступность содержимого с Android и поведение переходов.
- [ ] Проверить на устройстве, какие ссылки требуют отдельной обработки (фреймы, относительные URL, PDF, внешние ссылки). В коде уже учтены CAICA HTTP/HTTPS frames и PDF по URL/MIME/Content-Disposition.
- [x] Зафиксировать ограничения источника и выбрать безопасный способ загрузки/отображения: использовать только анонимно доступные материалы CAICA; закрытые регистрацией разделы пропускать.

### Этап 1. Каркас AIP Parser в приложении
- [x] Добавить пункт «AIP Parser» в главное меню.
- [x] Создать отдельный экран с областью просмотра.
- [x] Добавить кнопку «Меню» в левом верхнем углу.
- [x] Реализовать выдвижную левую панель.
- [x] Реализовать базовую системную навигацию и возврат из HTML/PDF. Визуальную и поведенческую проверку на устройстве ещё выполнить.

### Этап 2. Динамическая навигация CAICA
- [ ] Получать полную структуру AIP из реальной навигации исходного frameset CAICA, включая все доступные разделы и вложенные страницы.
- [x] Переключить источник меню на указанный пользователем frameset `https://www.caica.ru/ANI_Official/Aip/html/eng.htm`; извлекать ссылки из доступных same-origin фреймов.
- [ ] Представлять её в виде раскрывающегося дерева с сохранением исходной иерархии: AIP (GEN/ENR/AD), поправки AIRAC, дополнения AIP, циркуляры AIC, NOTAM и другие доступные разделы.
- [ ] Поддержать выбор раздела, переходы вперёд/назад и индикацию текущего пункта.
- [ ] Корректно обрабатывать загрузку, отсутствие сети и ошибки источника.
- [x] Не создавать фиктивные пункты меню: дерево строится только из ссылок, реально найденных в исходном frameset и его доступных фреймах; персональные папки исключены.
- [x] Не реализовывать вход, регистрацию, хранение учётных данных или автоматическую авторизацию. Разрешить WebView отображать CAPTCHA, если CAICA её покажет, чтобы пользователь мог пройти её вручную. Путь `/ANI_Official/` разрешён как заданный источник; `/person/` и `/personal/` исключены.
- [x] Ограничить переходы HTTP/HTTPS-страницами доверенных доменов CAICA и показывать отдельное сообщение для HTTP 401/403/404 вместо пустого экрана.

### Этап 3. Область просмотра
- [x] Реализовать отображение выбранных HTML-страниц внутри AIP Parser через WebView. Проверка реальных страниц и фреймов остаётся открытой.
- [x] Реализовать открытие PDF в существующем PdfPagesViewer с анонимной загрузкой, проверкой сигнатуры и кэшированием; определять PDF также по MIME type и Content-Disposition, если URL не имеет расширения `.pdf`. Проверка реальных публичных PDF остаётся открытой.
- [ ] Проверить масштабирование, прокрутку, поворот экрана и возврат к меню.
- [ ] Обработать относительные ссылки и переходы между страницами.
- [ ] Проверить работу на нескольких типах содержимого и в разных ветках каталога: GEN, ENR, все группы AD (книги 1/2/4), а также AIRAC amendments, AIP supplements, AIC и NOTAM. ULLI — только один из контрольных примеров, не ограничение области охвата.

### Этап 4. Проверка и стабилизация
- [ ] Проверить все основные ветки меню и глубокую вложенность, не ограничиваясь одним аэродромом.
- [x] Добавить unit-тесты парсера карты сайта: вложенность, фильтрация внешних/не-HTTPS и зарегистрированных разделов, сохранение query-параметров PDF, дополнительные публичные каталоги, PDF MIME/Content-Disposition, а также кодированные и повторно кодированные защищённые URL. Последние изменения проверены GitHub Actions.
- [ ] Проверить HTML-страницы и публичные PDF из GEN, ENR, разных групп AD, а также из доступных без авторизации разделов изменений/дополнений/AIC/NOTAM.
- [ ] Убедиться, что выход из AIP Parser и системная кнопка «Назад» работают ожидаемо.
- [x] Запустить unit-тесты и сборку Android APK в GitHub Actions: оба workflow (`Android build` и `Android update-system checks`) успешно завершились для исходного коммита `360a2087` и актуального на тот момент HEAD `61619b5` (unit tests, APK build, version/artifact checks и artifact upload).
- [ ] Проверить работу на устройстве и оформить результаты в этом TODO. Отдельно убедиться, что закрытые регистрацией разделы корректно пропускаются.

## Результаты исследования источника

- Страница legacy `eng.htm` использует устаревший HTML frameset: браузерный просмотрщик сообщает об отсутствии поддержки frames.
- Прямое получение `menueng.htm` / `menurus.htm` через доступный веб-просмотрщик не удалось; точный синтаксис команд меню и формат ссылок пока не подтверждены независимо.
- Обнаружен новый каталог CAICA: `https://aip.caica.ru/products/?lang=ru` и английская версия `https://aip.caica.ru/products/?lang=en`. Он описывает состав AIP: GEN, ENR и AD; в перечне международных аэродромов присутствует Санкт-Петербург/Пулково (ULLI), позиция 55. Каталог подтверждает наличие аэродрома в структуре AD, но не раскрывает через доступный веб-просмотрщик прямые ссылки на его страницы/PDF.
- В разделе `https://aip.caica.ru/DocAni/?lang=en` обнаружена отдельная навигация «Official Aeronautical Information»: пункт AIP и ветки AIRAC amendments, AIP supplements, AIC, NOTAM и др. Ссылка AIP ведёт на `https://aip.caica.ru/ANI_Official/Aip/?lang=en`; сам каталог документов через веб-просмотрщик недоступен, поэтому доступность без авторизации и точные дочерние URL ещё надо проверить в Android WebView.
- Для HTML-версии AIP обнаружен более конкретный адрес: `https://aip.caica.ru/ANI_Official/Aip/html/eng.htm` / `.../rus.htm`. Он согласуется с опубликованными внешними ссылками на старую HTML-навигацию CAICA. Внешние материалы также показывают типовую структуру PDF-путей внутри каталога, например `/ANI_Official/Aip/aip/enr/enr1/enr1.11.pdf`; это пример структуры ENR, а не проверенная ссылка на ULLI.
- Отдельная страница CAICA со сборниками полётной аэронавигационной информации содержит ULLI (Санкт-Петербург/Пулково), но это самостоятельный продукт и не заменяет полный AIP GEN/ENR/AD.
- Карта сайта CAICA подтверждает, что область официальной АНИ шире самого базового AIP: в ней перечислены AIP, варианты поправок AIRAC (полный комплект и отдельные книги AD), поправки к AIP, сборники данных для кодирования навигационной базы, дополнения к AIP, циркуляры АНИ, NOTAM и перечни действующих NOTAM. Это реальные отдельные ветки каталога, их нельзя терять при проектировании меню.
- В опубликованной форме заказа CAICA указано, что доступ через интернет к GEN, ENR и полному комплекту AD, действующим поправкам/дополнениям/AIC и перечням NOTAM предоставляется H24 бесплатно; отдельный индивидуальный доступ с паролем описан отдельно. Это полезный ориентир, но фактическую доступность каждого раздела без авторизации необходимо проверить прямыми анонимными запросами.
- Следующий приоритет проверки: открыть HTML AIP и каталог AIP непосредственно на Android/в обычном браузере, проверить фактическое меню и найти AD 2.1 ULLI, затем проверить реальные PDF-ссылки и их редакции. До такой проверки не менять базовый URL и не подменять меню предположительной структурой.
- Текущая ветка PR #17 уже использует `/map_sait/?lang=en` вместо legacy frameset и `menueng.htm`. Карта сайта содержит отдельные ссылки на AIP, варианты AIRAC, RNAV coding-data manuals, AIP SUP, AIC, NOTAM, Obstacles Manual и персональные папки. Однако HTML-дерево приложения пока не подтверждено на реальном Android WebView; полнота вложенности и анонимная доступность каждой ветки остаются непроверенными.
- При отдельной проверке индекса CAICA обнаружены примеры открытых страниц с файлами вне закрытой папки Official Aeronautical Information: `/dnlddb_map/?lang=en` (PDF-бюллетени изменений обзорных карт МВЛ, включая запись `S.PETERBURG_izd_1_25_1_2`) и `/rnkcdr/?lang=en` (список опубликованных наборов RNK). Это подтверждает наличие на сайте отдельных публичных веток, но не доказывает публичность `/ANI_Official/...`.
- Ссылки карты сайта разрешаются относительно `https://aip.caica.ru/map_sait/?lang=en`; переходы ограничены HTTPS и доменами CAICA. По ссылкам карты сайта установлены отдельные входы: AIP `/ANI_Official/Aip/`, AIRAC `/ANI_Official/dnldaip/`, AIP SUP `/ANI_Official/dnldsup/`, AIC `/ANI_Official/dnldaic/`, NOTAM `/ANI_Official/notam/`, Obstacles Manual `/ObstacleList/eng/`. Веб-просмотрщик не смог открыть внутренние каталоги, поэтому эти URL не считаются подтверждённо публичными.
## English-only implementation rule

- All AIP Parser navigation labels, screen controls, loading/error messages, and app-authored descriptions must be English-only.
- Always use the English CAICA catalogue/source URLs where the site provides an English variant (for example, `?lang=en` and `eng.htm`).
- Do not add Russian UI strings, Russian menu variants, language switching, or automatic translation.
- Do not translate source documents. Open the English source variant as published; if the source itself contains Russian content, leave it unchanged and record that limitation rather than silently translating it.

## Confirmed catalogue scope (official CAICA pages)

The English CAICA Products page and English Sitemap expose the following top-level Official Aeronautical Information branches:
- AIP.
- AIRAC Amendments: complete GEN/ENR/AD sets and separate AD book 1, book 2, and book 4 sets; both 42-day and 28-day variants are listed.
- Non-AIRAC AIP Amendments.
- Data supporting navigation database coding for RNAV procedures (complete AD and separate AD book 1/2/4 variants, including 42-day and 28-day sets).
- AIP Supplements.
- Aeronautical Information Circulars (AIC).
- NOTAM.
- Obstacles Manual.
- Personal folders and aeronautical tablet folders (availability may depend on account permissions).

Official source pages:
- https://aip.caica.ru/products/?lang=en
- https://aip.caica.ru/DocAni/?lang=en
- https://aip.caica.ru/map_sait/?lang=en

Access policy: AIP Parser must use only content that is available publicly without signing in. Do not implement login, registration, credential storage, or authenticated-session handling. If a CAICA folder or document requires registration, do not access it; show a clear unavailable/public-access message and continue with other public branches. The CAICA English Download page explicitly states that Official Aeronautical Information folders are available only to registered users, so those protected folders are outside the parser's scope unless CAICA also exposes a separate anonymous public copy.

## Технические принципы

- Сначала исследовать реальную структуру CAICA; не предполагать, что все разделы устроены одинаково.
- Не копировать и не перепечатывать содержимое PDF: для последующей сборки использовать исходные PDF-страницы.
- Предусмотреть понятные состояния загрузки и ошибки, чтобы сбой одного ресурса не выглядел как пустой раздел.
- Не перегружать сайт частыми запросами; учитывать ограничения источника.
- Не менять существующую работу раздела «Документы», поиск и закладки.
- Сохранять текущую архитектуру приложения и покрывать новую логику тестами там, где это возможно.

## Журнал выполнения

- **2026-12-08** — В парсере карты сайта исправлена обработка HTML-экранирования `&amp;` в URL: query-параметры ссылок теперь передаются корректно (например, `?lang=en&amp;download=1` превращается в `?lang=en&download=1`). Добавлен unit-тест на этот случай. Реальный Android/CAICA тест и CI для новых коммитов ещё не подтверждены.


- **2026-12-08** — Поиск по индексу CAICA выявил примеры открытых разделов с файлами: `/dnlddb_map/?lang=en` (PDF-бюллетени изменений обзорных карт МВЛ, включая запись S.PETERBURG) и `/rnkcdr/?lang=en` (списки наборов RNK). Эти ветки отделены от `/ANI_Official/...`, доступность которого без регистрации пока не подтверждена. Следующий шаг — проверить открытие таких списков и вложенных PDF в приложении.



- **2026-12-08** — По ревизии текущего экрана уточнён статус: HTML-страницы уже открываются через WebView, PDF — через `PdfPagesViewer`; эти пункты отмечены как реализованные на уровне кода, но реальные страницы, фреймы и PDF ещё не проверены на устройстве. Уточнена формулировка публичного доступа: запросы анонимные, а HTTP 401/403 считаются недоступными; предварительная фильтрация закрытых ссылок из дерева пока не реализована.



- **2026-12-08** — Повторно проверена английская карта сайта CAICA. Подтверждено, что она перечисляет отдельные ветки AIP, AIRAC, RNAV coding-data manuals, AIP SUP, AIC, NOTAM, Obstacles Manual и folders; извлечены точные входные URL основных веток. Веб-просмотрщик не открыл внутренние каталоги, поэтому публичность веток не подтверждена. Исправлены устаревшие заметки TODO, которые ошибочно описывали текущую реализацию как legacy frameset. Проверка Android и анонимного доступа остаётся открытой.



- **2026-12-08** — Добавлены unit-тесты парсера карты сайта: проверяются вложенные пункты, фильтрация внешних и HTTP-ссылок, а также PDF URL с query-параметрами. Парсер очищен от Android-only HTML API, чтобы логика разбора проверялась обычными JVM unit-тестами. CI для последней версии ещё выполняется.
- **2026-12-08** — Загрузчик карты сайта дополнительно защищён от перенаправлений: максимум пять переходов, каждый адрес проверяется на HTTPS и домен CAICA; обработка выполняется анонимно, без cookies. Последняя проверка Android build и update-system checks для коммита `de38d24` ещё выполняется.

- **2026-12-08** — Ветка навигации переведена с устаревшего legacy `menueng.htm` на динамическую загрузку английской карты сайта CAICA (`/map_sait/?lang=en`). Парсер сохраняет вложенность HTML-списков, извлекает реальные ссылки, отбрасывает внешние/не-HTTPS адреса и не создаёт фиктивные пункты. Исправлено распознавание PDF-ссылок с query-параметрами. Сборка и проверка парсера на живом Android WebView ещё требуются; полнота и публичность каждой ветки не объявляются подтверждёнными.

- **2026-12-08** — Обновлена обработка ограничений публичного доступа: WebView блокирует переходы на HTTP и внешние домены; для HTML-страниц и PDF добавлены понятные сообщения при HTTP 401/403/404 и при ответе, который не является PDF. Это не подтверждает доступность всех веток: фактическая проверка каталогов и Android-устройства остаётся открытой.

- **2026-12-08** — PR #16 с планом работ объединён в `main`. Создана ветка `feat/aip-parser-browser`. Добавлены отдельный экран AIP Parser, пункт главного меню, англоязычные строки, загрузчик дерева CAICA и встроенный просмотр HTML/PDF. Реальную доступность меню, разбор всех уровней и PDF-переходы предстоит подтвердить сборкой и проверкой на устройстве.
- **2026-12-08** — CI для базовой реализации PR #17 прошёл: unit tests, debug APK build и проверки системы обновления успешны. В ходе ревизии исправлен стартовый адрес на исходную страницу `eng.htm`; парсер меню переработан для команд на нескольких строках/в одной строке, корневых ссылок и пустых href. Проверка фактического содержимого файлов меню и ULLI остаётся открытой; для последующих изменений запущены повторные CI-проверки.
- **2026-12-08** — Последний коммит ветки `93dc12c` прошёл оба актуальных CI workflow: Android build и Android update-system checks. Этап 1 отмечен выполненным по коду; реальная проверка CAICA-меню, ULLI и поведения на Android-устройстве остаётся обязательной перед слиянием.
- **2026-12-08** — Дополнительно обнаружен новый публичный каталог CAICA `aip.caica.ru/products/` с индексируемой структурой GEN/ENR/AD и перечнем международных аэродромов. Добавлена задача сравнить его с legacy-источником `eng.htm` до выбора окончательного механизма навигации. Пока не подтверждены прямые ссылки на PDF и полнота каталога для сценария ULLI.
- **2026-12-08** — Найден раздел CAICA «Official Aeronautical Information» (`/DocAni/`) и официальный AIP-каталог (`/ANI_Official/Aip/`). Также подтверждён HTML-вход AIP `/ANI_Official/Aip/html/eng.htm` / `rus.htm`; внешние источники показывают структуру PDF-путей внутри `.../Aip/aip/...`. Прямое открытие каталога через веб-просмотрщик недоступно, поэтому проверка фактического меню, авторизации и ULLI перенесена на Android/обычный браузер. Базовый URL приложения пока не меняется без подтверждения.

- **2026-12-08** — Уточнена область проекта: AIP Parser должен покрывать всю структуру официальной АНИ CAICA, а не один аэродром. По карте сайта зафиксированы все основные категории: AIP, поправки AIRAC и к AIP, дополнения, AIC, NOTAM/перечни действующих NOTAM, сборники данных для кодирования НБД и отдельные документы АНИ. Добавлена проверка разных веток и типов файлов; ULLI оставлен только как один из тестовых примеров.

- **2026-12-08** — CI re-run for commit `9adedc9` passed: Android build and Android update-system checks. The AIP Parser interface was fixed to English-only (without changing the app-wide language setting). The official English CAICA Products page and Sitemap were reviewed; the confirmed catalogue includes AIP, AIRAC variants, AIP amendments, RNAV coding-data manuals, AIP SUP, AIC, NOTAM, Obstacles Manual, and personal folders. The public download page indicates that official aeronautical information folders may require registered-user access, so anonymous access must be verified per branch before changing the source implementation.


- **2026-12-08** — Rechecked the live English CAICA Products and Download pages. The Products page continues to list the broad publication catalogue (AIP, AIRAC sets, RNAV coding-data manuals, AIP SUP, AIC, NOTAM, Obstacles Manual and personal folders). The English Download page explicitly says that access to Official Aeronautical Information folders is available only to registered users. This is stronger evidence than the earlier tentative wording; the app must not present protected downloads as anonymously available.
- **2026-12-08** — Hardened PDF retrieval: validate the PDF signature, use a SHA-256 cache key, write to a temporary file before caching, and manually handle a limited number of redirects. Each redirect must remain HTTPS on a CAICA host. PDF requests do not attach session cookies or credentials; only anonymously accessible public PDFs are accepted.
- **2026-12-08** — GitHub Actions for commit `c52dad4` completed successfully: Android build and Android update-system checks. Additional redirect-hardening changes were committed afterwards and require their own CI run.

- **2026-12-08** — Зафиксировано решение пользователя: AIP Parser работает только с материалами, доступными без авторизации. В коде PDF-загрузчика удалены CookieManager и передача сессионных cookies (коммит `2035fdb`). В TODO и описании PR #17 отражено: не реализовывать логин/регистрацию, не обращаться к закрытым папкам; показывать только публично доступные материалы. Проверка реальных публичных веток и Android-поведение остаются незавершёнными.


- **2026-12-08** — Подтверждена отдельная англоязычная публичная страница RNK/CDR на `https://post.caica.ru/rnkcdr/?lang=en` (в индексе видны 13 наборов папок). Это поддомен CAICA, поэтому текущая проверка доверенного домена допускает его. Добавлен unit-тест, фиксирующий поддержку ссылок на доверенные поддомены CAICA. Веб-индексация подтверждает список папок, но фактическое скачивание файлов и открытие вложенных папок в Android пока не проверены; закрытые Official Aeronautical Information папки не считаются публичными.


- **2026-12-09** — AIP Parser подключён к двум англоязычным картам сайта CAICA: `aip.caica.ru/map_sait/?lang=en` и `post.caica.ru/map_sait/?lang=en`. Из дополнительной карты в отдельную ветку меню отбираются только подтверждённые публичные каталоги: CDR на RNK серии R (`/rnkcdr/`), бюллетени изменений обзорных карт МВЛ (`/dnlddb_map/`), бюллетени изменений РНК МВЛ (`/dnlddb_mvl/`) и оперативные изменения РНК (`/OperRNC/`). Персональные папки и другие разделы в дополнительную ветку не добавляются. Если дополнительная карта сайта временно недоступна, основное дерево AIP продолжает загружаться.
- **2026-12-09** — Добавлена обработка PDF-загрузок по MIME type и Content-Disposition, а не только по расширению URL; PDF по-прежнему проверяется по сигнатуре `%PDF-` перед открытием. Добавлены unit-тесты для относительных ссылок дополнительной карты, фильтра публичных каталогов и определения PDF по HTTP-метаданным. CI и Android-проверка этих изменений ещё не подтверждены.


## Дополнительные публичные каталоги CAICA

Для расширения охвата используется отдельная английская карта сайта `https://post.caica.ru/map_sait/?lang=en`. Из неё в ветку `Additional Public CAICA Resources` выбираются только подтверждённые публичные каталоги:
- `https://post.caica.ru/rnkcdr/?lang=en` — Conditional Routes (CDR) on RNK Series R.
- `https://post.caica.ru/dnlddb_map/?lang=en` — Bulletin of changes to local airway overview charts.
- `https://post.caica.ru/dnlddb_mvl/?lang=en` — Bulletin of changes of RNK for local airways.
- `https://post.caica.ru/dnlddbch/?lang=en` — Bulletin of DB changes.
- `https://post.caica.ru/dnlddb_r/?lang=en` — Bulletin of changes to RNK Series R.
- `https://post.caica.ru/OperRNC/?lang=en` — Operational changes to RNK.

Вторичная карта необязательна: если она недоступна, основное дерево AIP всё равно загружается. Закрытые персональные папки не включаются в дополнительную ветку. Открытие папок и PDF внутри этих каталогов ещё требуется проверить на Android.


- **2026-12-09** — Повторно проверены оба workflow GitHub Actions для коммита `b1c6ea6`: Android build и Android update-system checks завершились успешно; unit tests и сборки APK прошли. Дополнительная ревизия выявила, что основная карта сайта могла показывать ветки `/ANI_Official/`, хотя CAICA явно помечает Official Aeronautical Information как доступные только зарегистрированным пользователям. Эти URL теперь исключаются из дерева, а переходы на них блокируются. Определение PDF расширено на MIME-типы с `pdf` (включая `application/x-pdf`) и корректно работает даже при пустом URL. Добавлены тесты; CI для новых коммитов ожидается.

- **2026-12-09** — По дополнительной проверке CAICA уточнено назначение публичных каталогов и расширен allowlist: добавлены отдельные открытые разделы бюллетеней изменений БД (`/dnlddbch/`) и РНК серии R (`/dnlddb_r/`); `/dnlddb_map/` уточнён как бюллетень изменений обзорных карт МВЛ. Индекс CAICA показывает открытые PDF-файлы в этих каталогах и в `/dnlddb_mvl/`, `/OperRNC/`; Android-проверка скачивания всё ещё требуется.

- **2026-12-09** — Проверена страница Personal Folders: она запрашивает номер папки, поэтому URL `/person/` и `/personal/` добавлены к защищённым сегментам и исключаются из sitemap; прямые переходы также блокируются. Добавлены unit-тесты для обоих вариантов. Публичный раздел `/OperOMI/` содержит ZIP-архивы (35 файлов, около 547 MB суммарно), поэтому пока не включён в PDF-каталог: текущий просмотрщик поддерживает PDF, а безопасная загрузка/обработка ZIP ещё не реализована. `/OperONVP/` проверен — папка пуста и не добавляется в меню.

- **2026-12-09** — Усилена проверка PDF: обработчик теперь принимает только непустые HTTPS URL на доверенных доменах CAICA; MIME/Content-Disposition больше не могут превратить внешний или HTTP URL в допустимую загрузку. Каждый redirect PDF повторно проверяется на доверенный хост и защищённые сегменты `/ANI_Official/`, `/person/`, `/personal/`. Добавлены тесты для внешних/HTTP URL, пустого URL и защищённых PDF-путей.

- **2026-12-09** — Усилена анонимность встроенного браузера AIP Parser: на время открытия экрана WebView отключает приём cookies и сторонних cookies, а при выходе восстанавливает прежнюю глобальную настройку Android WebView. Проверка защищённых путей дополнена декодированием URL-сегментов (включая повторное percent-encoding), чтобы варианты /ANI_Official/, /person/ и /personal/ не обходили фильтр из-за кодирования. Добавлены unit-тесты для закодированных и повторно закодированных защищённых адресов. Изменения находятся в коммитах b066fbeb, 4dc276f3, 9eff28a6 и 360a2087. GitHub Actions успешно завершились для коммита `360a2087`; затем оба workflow повторно успешно прошли и для HEAD `61619b5`. Проверка на реальном Android-устройстве остаётся открытой. Проверка на реальном Android-устройстве остаётся открытой.


- **2026-12-09** — При дополнительной проверке фильтра защищённых CAICA-путей обнаружен крайний случай: трёх циклов декодирования недостаточно для глубоко вложенного percent-encoding, а некорректное кодирование могло оставаться нераспознанным. Проверка переведена на последовательное декодирование до 8 проходов; остаточное кодирование после лимита и ошибки декодирования блокируются (fail closed). Добавлены тесты для глубоко закодированного и некорректного защищённого URL. Коммиты: `f3d87761`, `c4df185b`. Оба GitHub Actions workflow для `c4df185b` завершились успешно (unit tests, APK build, version/artifact checks). Проверка на реальном Android-устройстве остаётся открытой.

- **2026-12-09** — Для PDF-загрузчика добавлено ограничение размера 150 MB: предварительная проверка `Content-Length` и дополнительный контроль фактически скачанных байтов, в том числе если сервер не сообщает размер. При превышении лимита временный файл не попадёт в кэш и не откроется. Добавлены unit-тесты на допустимый и превышающий лимит поток. Коммиты: `e1064abe`, `a75b225f`. CI для актуального кода запущен; результаты ожидаются.


- **2026-12-09 — Регрессия по результатам проверки на устройстве.** На debug APK меню CAICA показало HTTP 403 («The CAICA navigation catalogue is not publicly available»). Исправлена устойчивость загрузки: если основной sitemap `aip.caica.ru` недоступен анонимно, приложение использует английский sitemap `post.caica.ru` как полноценный резервный источник. Зарегистрированные и персональные пути по-прежнему отфильтровываются. Добавлен unit-тест, имитирующий HTTP 403 основного источника и проверяющий резервную загрузку без защищённых разделов. Коммиты: `23580565`, `be6a2deb`. Повторная сборка и проверка на Android-устройстве ожидаются.


- **2026-12-09 — Повторная debug-сборка после исправления резервного sitemap.** Android build workflow завершился успешно на коммите `23580565` (unit-тесты, сборка APK, проверка версии и загрузка артефакта). Android update-system checks завершился успешно на коммите `be6a2deb` (unit-тесты, сборка debug APK, проверка и загрузка артефакта). Получен `app-debug.apk` (52 564 684 байта; SHA-256 `5310aed65cd084f7b8733c929e4c4ce16bea350d753737dd3f8855d4ca975a95`). APK собран с исправлением резервной загрузки и новым unit-тестом. Установка и повторная проверка на реальном устройстве остаются открытыми.


- **2026-12-09 — Возврат к указанному пользователем источнику.** Удалена загрузка меню из посторонних sitemap `aip.caica.ru/map_sait` и `post.caica.ru/map_sait`. Начальная точка меню теперь — точный URL пользователя `https://www.caica.ru/ANI_Official/Aip/html/eng.htm`; WebView открывает оригинальную HTML frameset-страницу, чтобы её собственные фреймы и навигация работали как на сайте. Путь `/ANI_Official/` больше не блокируется; личные каталоги `/person/` и `/personal/` остаются заблокированы. Добавлен тест точного стартового URL. Следующий технический шаг — получить из фактической загрузки WebView имена и URL фреймов, затем построить нативное дерево меню на основе навигационного фрейма. Пока в боковом меню только корневой пункт AIP; извлечение иерархии ещё не завершено. Коммиты: `13189fb0`, `d0d1dd37`, `40e0a534`, `94e3bdbb`.


- **2026-12-09 — Диагностика legacy frameset.** Проверена исходная страница пользователя: это HTML frameset, а не sitemap. В WebView обнаружено ограничение: обработчик навигации запрещал весь HTTP, а режим mixed content не был настроен. Для старого сайта это могло блокировать вложенные фреймы, даже когда стартовый HTTPS URL открывался. Добавлен режим `MIXED_CONTENT_COMPATIBILITY_MODE` и разрешена навигация только по HTTP/HTTPS адресам доверенных доменов CAICA; персональные пути по-прежнему запрещены. Добавлены unit-тесты на разрешённые legacy HTTP-фреймы, внешний домен, личные папки и file URL. Коммиты: `bc550ede`, `791da510`. Следующая обязательная проверка — увидеть фактические фреймы на устройстве; затем извлечь их навигационные ссылки в дерево меню.


- **2026-12-09 — Первый этап извлечения меню из реальных фреймов.** После загрузки исходного frameset `eng.htm` WebView теперь выполняет JavaScript, который обходит главную страницу и доступные same-origin дочерние фреймы, собирает ссылки с текстовыми названиями и передаёт их в нативное боковое меню. Добавлена фильтрация ссылок: только HTTP/HTTPS CAICA, без персональных путей; PDF не попадают в дерево навигации. Добавлен unit-тест преобразования результата JS в список меню. Это пока плоский список ссылок, не иерархическое дерево: следующим шагом необходимо получить и сохранить вложенность исходных `UL/LI` и проверить фактическую доступность фреймов на устройстве. Коммиты: `90ae3b31`, `8cb853ba`.


## Current implementation status — 2026-12-09

**Out of scope — permanently excluded:** combining, concatenating or merging multiple PDF files into one document. Do not implement or plan PDF-merging functionality. The parser opens individual source pages and individual PDF files only.

- [x] Use the exact user-provided entry point: `https://www.caica.ru/ANI_Official/Aip/html/eng.htm`.
- [x] Keep the original CAICA frameset in the WebView; do not substitute the unrelated sitemap catalogues.
- [x] Permit CAICA HTTP/HTTPS frame navigation while keeping external hosts and personal folders blocked.
- [x] Keep JavaScript, DOM storage and cookies available in the WebView so a CAICA CAPTCHA, if presented, can be completed manually by the user. No CAPTCHA bypass or automated authentication.
- [x] Extract navigation from accessible same-origin frames and convert the result into native menu nodes.
- [x] Preserve nested navigation levels from the source UL/LI lists instead of flattening all anchors.
- [x] Ignore PDF links in the navigation tree; PDFs continue through the existing download and PDF-viewer flow.
- [x] Avoid replacing the complete menu with a partial menu from an individual subframe callback.
- [x] Add a unit test for a three-level navigation tree and filtering of a protected personal-folder child.
- [ ] Verify on a physical Android device that CAICA's live frames expose the expected nested navigation tree and that all sections can be opened.
- [ ] Verify manually that a CAPTCHA, if CAICA presents one, is interactive and can be completed in the embedded WebView.
- [ ] Verify public HTML pages and PDF documents from multiple AIP sections, not only ULLI.
- [ ] Run and inspect both GitHub Actions workflows for the latest branch HEAD; do not treat earlier green runs as validation of these changes.
- [ ] After CI and device verification, review the full menu for missing branches, duplicate labels, broken links and layout issues.

**Important source rule:** The menu source is only the exact frameset URL above. The former sitemap-based implementation and supplementary sitemap catalogues are historical work and must not be used as alternate menu sources for this feature.


- **2026-12-09 — CI log review for HEAD `1b428018`.** Both workflows reached unit tests and failed on the same stale assertion: a deeply percent-encoded `/ANI_Official/` path was still expected to be blocked. This contradicted the agreed rule that the official AIP frameset and its pages are allowed while only personal folders are excluded. Updated the assertion to expect the official path to remain allowed. The previous failure was not caused by JSON parsing or Kotlin compilation; both completed successfully. CI must be rerun on the new commit before treating the branch as green.


- **2026-12-09 — UI correction after device feedback.** The original CAICA frameset was incorrectly displayed in the main viewing area, duplicating the website's own navigation instead of placing the parsed structure in the app's Menu drawer. The screen now uses a separate invisible WebView to load the exact frameset URL and extract its navigation tree; the visible viewer starts with an English prompt and opens only the page/PDF selected from the native drawer. Swipe gestures for opening the drawer are disabled; the Menu button is the only drawer-opening control. This code correction passed both GitHub Actions workflows (Android build and update-system checks) on commit `d95333c1be81dc07eb5b9235915bc35fd23daf48`. Device verification of the extracted menu and navigation remains pending.


- **2026-12-09 — Возврат к проверенной реализации AIP Parser.** Восстановлен экран/парсер из пользовательской рабочей сборки (исходный коммит `617d03a7cf8e815c3cb1debc0fc8cb1344ae5c9e`). Единственное функциональное изменение выбора языка меню: теперь всегда загружается `menueng.htm`, независимо от языка Android; `menurus.htm` больше не выбирается. UI, дерево навигации, просмотр HTML/PDF и обработка CAPTCHA оставлены как в проверенной реализации. Требуется CI и повторная проверка на устройстве.


- **2026-12-09 — Исправление вызова восстановленного экрана.** После возврата проверенной реализации CI обнаружил, что `PilotApp.kt` вызывал `AipParserScreen()` без обязательного `languageTag`. Вызов исправлен на `AipParserScreen(languageTag = languageTag)`; сам парсер по-прежнему всегда загружает только `menueng.htm`. Запущена повторная проверка обоих workflow. Проверка на физическом устройстве остаётся открытой.


- **2026-12-09 — Исправление CI после возврата проверенного парсера.** Причина падения `:app:compileDebugUnitTestKotlin`: оставшийся `AipSitemapParserTest.kt` проверял удалённые методы и модели экспериментального sitemap/hidden-WebView парсера (`parseSitemap`, `parseAipFrameLinksJson`, `isPdfDownload` и др.), которых нет в рабочей реализации из `617d03a`. Этот устаревший тестовый файл удалён; функциональность приложения не менялась. Требуется повторный CI.


- **2026-12-09 — Проверка английского меню завершена на уровне CI.** Для HEAD `004db68550a8b59543f3d08fecb7c3476556867b` оба workflow завершились успешно: Android build (`48339162198`) и Android update-system checks (`48339162328`). Создан debug artifact `YC-navigator-2.8`, artifact ID `16302469851` (сборка 25,240,774 байта). В исходнике `AipMenuRepository` принудительно использует `menueng.htm`; выбор `menurus.htm` удалён. Проверка установки и навигации на физическом Android-устройстве остаётся за пользователем.


## PDF viewer zoom controls and pinch focus — 2026-12-09

- [x] Make the viewer tools panel and zoom bar share one visibility state: the first tap shows both, the next tap hides both.
- [x] Remove the zoom bar's independent three-second auto-hide timer.
- [ ] Keep the current document point beneath the two-finger pinch centroid while scaling, including horizontal and vertical scroll positioning; first attempt did not hold the document under the fingers in device testing.
- [x] Serialize pinch correction jobs with a Mutex so asynchronous layout/scroll corrections cannot run concurrently.
- [x] Correct vertical LazyColumn anchor offset including the negative viewportStartOffset/content-padding convention, and account for the fixed 16 dp horizontal page inset when calculating the pinch focal point.
- [x] Run unit tests and both Android GitHub Actions workflows for the latest correction. Both passed on PR HEAD `efde2a3d1cd0e612fe3a365b21fba668f8955b2e`: Android build run `48358749767`; update-system checks run `48358749817`.
- [ ] Verify on a physical Android device that one tap shows both UI elements, the second tap hides both, and pinch zoom remains focused under the fingers.

## PDF bookmarks in AIP Parser — 2026-12-09

- [x] Connect the PDF viewer's existing bookmark action to a dedicated AIP bookmark store; the previous AIP screen did not pass the callback, so the button was a no-op.
- [x] Persist AIP PDF bookmarks locally with the PDF URL, document title, page index and bookmark name.
- [x] Show the bookmarks button in the AIP top bar only while at least one AIP PDF bookmark exists.
- [x] Open a bookmark drawer using the same navigation-drawer presentation as the AIP menu.
- [x] Open the selected PDF and navigate to its saved page; support multiple bookmarks in one PDF.
- [x] Keep AIP PDF bookmarks separate from the existing Documents section bookmarks. HTML page bookmarks are not part of this task.
- [x] Run unit tests and both Android GitHub Actions workflows for the updated PR HEAD. Both workflows passed for commit `f8392a3b47015260d5f0a2881956aad8422518e1` (Android build run `48346809631`; update-system checks run `48346809792`). Debug APK artifact `YC-navigator-2.8`, artifact ID `16304649424`.
- [ ] Verify on a physical Android device: add a bookmark, restart the app, open the bookmark list, navigate to the saved page, and confirm the top-bar button disappears after the last bookmark is removed.


- **2026-12-09 — Повторное исправление pinch zoom после проверки пользователем.** Первая реализация не удерживала документ под пальцами. Убраны конкурирующие асинхронные задачи коррекции: каждое событие pinch теперь обрабатывается последовательно в pointer-input coroutine. Исправлен расчёт вертикального scroll offset для LazyColumn; горизонтальный расчёт учитывает фиксированный внутренний отступ страницы 16 dp. Реальная проверка на устройстве после новой сборки обязательна.

- **2026-12-09 — Уточнение вертикальной геометрии pinch zoom.** При проверке семантики LazyColumn выяснено, что `scrollToItem` выравнивает элемент относительно края контента после верхнего padding, а `viewportStartOffset` при padding отрицательный. Исправлен знак этой поправки: целевой scroll offset рассчитывается как `-viewportStartOffset - desiredItemTop`. CI должен пройти уже на обновлённом HEAD.

- **2026-12-09 — Исправление компиляции обработчика pinch.** CI выявил, что вызов suspend-callback напрямую из `awaitEachGesture` запрещён ограниченным coroutine scope. Вызов перенесён в `launch` scope самого `pointerInput`, а `Mutex` сериализует асинхронные коррекции. Коммит: `50969bdeb05925cc365e1d0bc7c502433717c301`. Повторный CI и проверка на устройстве ещё не выполнены.


- **2026-12-09 — Повторное исправление coroutine scope pinch-обработчика.** Предыдущий вариант использовал `AwaitPointerEventScope` как `CoroutineScope`, из-за чего Kotlin отклонил `launch` и suspend-вызовы. Теперь дочерняя `CoroutineScope` создаётся из текущего coroutine context самого `pointerInput`; её Job остаётся привязан к жизненному циклу pointer input, а `Mutex` сериализует коррекции. Коммит: `65156f978d026aef6576a6591662c53efd3b9cd2`. Требуется повторный CI; фокус pinch на устройстве ещё не подтверждён.

- **2026-12-09 — CI и debug APK после исправления pinch coroutine scope.** Оба workflow успешно завершились на HEAD `efde2a3d1cd0e612fe3a365b21fba668f8955b2e`: unit tests, Android debug APK build, APK existence/version checks и artifact upload прошли. Android build run `48358749767`, update-system checks run `48358749817`. Артефакт `YC-navigator-2.8`, ID `16311038717`; APK `app-debug.apk`, 52,582,352 байта, SHA-256 `095ae5da3e976c066f861af53cbb353154ea5897a5eb0492e830399b1f5abaaf`. Проверка поведения pinch zoom на физическом устройстве всё ещё обязательна.

## Live search in the AIP menu — 2026-12-09

- [x] Add a search field as the first element at the top of the AIP menu drawer.
- [x] Filter the complete menu tree immediately as the user types, including nested sections and aerodrome entries such as ULLI.
- [x] Show the matched menu item with its full parent path so duplicate or deeply nested labels remain understandable.
- [x] Open matching HTML/PDF entries through the existing navigation flow; selecting a folder expands its path in the normal tree.
- [x] Restore the normal AIP menu and its previous expanded state when the search query is cleared.
- [x] Verify live filtering, nested results, selection, and clearing the query on a physical Android device (user-confirmed).
- [x] When a search result is selected, expand its ancestor path, clear the query, keep the drawer open, scroll the target row into view, and mark it with a yellow outline.
- [x] Verify automatic scrolling and yellow outline on a physical Android device (user-confirmed).
- [x] Position the selected row near the top of the menu viewport, leaving enough context to see its parent section, and hide the software keyboard after selection.
- [x] Verify the improved positioning and keyboard dismissal on a physical Android device (user-confirmed).

- **2026-12-09 — Улучшение перехода из поиска.** По отзыву пользователя, автопрокрутка и жёлтая рамка работают, но найденная строка может оставаться внизу под открытой клавиатурой. После выбора результата теперь скрывается экранная клавиатура и снимается фокус с поля поиска; целевая строка прокручивается примерно на 48 dp ниже верхнего края области дерева, чтобы по возможности оставить видимым родительский раздел. Реальная проверка нового поведения ожидается.


## AIP Parser initial viewer state — 2026-12-09

- [x] Remove the automatic WebView navigation on entering AIP Parser. The viewer now remains idle until the user selects an HTML page or PDF from the native menu.
- [x] Start with the loading indicator disabled and show a neutral “Select a page from Menu” prompt instead of trying to open the obsolete default `/common/AirInter/validaip/html/eng.htm` URL.
- [x] Keep the menu fetch independent; selecting a menu entry still opens its corresponding page through the existing WebView/PDF flow.
- [x] Run both Android GitHub Actions workflows and verify on a physical Android device that AIP Parser opens immediately without a viewer timeout, while menu navigation and HTML/PDF opening continue to work (user-confirmed device check; CI runs 48379437498 and 48379437536).


## AIP Parser menu expansion persistence — 2026-12-09

- [x] Make every section collapsed on first launch, including Circulars.
- [x] Persist the user's expanded/collapsed section keys locally and restore them after reopening AIP Parser or restarting the app.
- [x] Keep search-result ancestor expansion transient; it does not overwrite the saved manual menu state.
- [x] Verify first-launch defaults, manual expand/collapse persistence, and restoration after app restart on a physical Android device (user-confirmed).

- **2026-12-09 — Persistent menu state.** Removed the automatic expansion of the first two root sections. The AIP menu now initializes collapsed when no saved preference exists, then stores the expanded-key set in app-private SharedPreferences whenever the user toggles a section. Search-driven expansion remains transient because only manual tree toggles write preferences. Physical-device verification is pending.



- **2026-12-09 — Проверка пользователя и debug APK для обновлений меню/просмотрщика.** Пользователь подтвердил успешную проверку на физическом устройстве: скрытие клавиатуры и подъём найденной строки, отсутствие стартового тайм-аута просмотрщика, сворачивание всех разделов при первом запуске и сохранение состояния раскрытия после повторного входа/перезапуска. Для HEAD `22ec4763dcfcc6f1edacbe7972a01301c3501d04` оба GitHub Actions workflow завершились успешно: Android build (`48379437498`) и Android update-system checks (`48379437536`). Debug artifact `YC-navigator-2.8`, ID `16320434501`; ZIP SHA-256 `611cb5979a1b22156e5b8b85b04f7380e287f4592c837955bcea0d165041d0a9`; APK SHA-256 `0ddac2da15fdc3d12781b9bf80577d03fd5f0045295cc5abd80b45d35b2f2eda`.


## Save AIP PDF to device — 2026-12-09

- [x] Add a Download icon to the PDF viewer's existing tools panel, alongside bookmarks and search; show it for AIP Parser PDFs only.
- [x] Open Android's system Create Document picker with a sanitized PDF filename.
- [x] Copy the already-downloaded PDF from the app cache to the user-selected destination without requesting broad storage permissions.
- [x] Show a success or error message after the save operation.
- [ ] Run both Android GitHub Actions workflows for the latest branch HEAD.
- [ ] Verify on a physical Android device that Download opens the system save dialog and the saved PDF can be opened from the selected location.

- **2026-12-09 — Download action implemented.** The viewer reuses its cached PDF rather than downloading it a second time. The system document picker lets the user choose Downloads or another destination; the app copies the original PDF bytes and confirms the result. Device verification is pending.


## Подготовка релиза 3.0 — 2026-12-09

- [x] Установить `versionName = "3.0"` и увеличить `versionCode` с 11 до 12.
- [x] Сохранить существующую конфигурацию release signing без изменения keystore, alias или паролей.
- [x] Переименовать debug CI artifact в `YC-navigator-3.0-debug`.
- [x] Сохранить release pipeline с проверкой SHA-256 сертификата, совпадающего с сертификатом установленной версии 2.7.
- [x] Прогнать оба Android GitHub Actions workflow на версии 3.0 (Android build run `48390937763`; Android update-system checks run `48390937816`; оба успешно завершились).
- [ ] После пользовательского решения слить PR #17 в `main`; только после этого допустим релизный тег `v3.0`, поскольку release workflow проверяет, что tagged commit является предком `main`.
- [ ] После появления тега `v3.0` проверить подписанный APK, совпадение сертификата, версию и SHA-256; проверить обновление через штатный updater.
- [ ] Обновить `version.json` только в рамках успешной публикации релиза: не объявлять 3.0 доступной до фактической загрузки APK.

**Важно:** GitHub Release не создаётся автоматически в рамках подготовки. Существующий release workflow публикует его только при push тега `v*` на commit, уже вошедший в `main`. Текущая конфигурация сохраняет проверку исходного сертификата подписи; signing secrets/keystore не изменялись.

- **2026-12-09 — Проверка CI версии 3.0.** На ветке `feat/aip-parser-browser` успешно завершились unit tests и сборка debug APK в обоих workflow. Android build: `48390937763`; Android update-system checks: `48390937816`. Релизный APK ещё не подписывался и не публиковался: workflow подписи/публикации запускается только тегом `v3.0` на commit, уже вошедшем в `main`, и дополнительно проверяет SHA-256 исходного сертификата v2.7.

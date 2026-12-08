# AIP Parser — план работ

## Цель

Добавить в YC Navigator отдельный раздел **«AIP Parser»** для просмотра аэронавигационной публикации CAICA:
https://www.caica.ru/common/AirInter/validaip/html/eng.htm

На первом этапе это встроенный браузер структуры AIP, а не загрузчик и объединитель PDF. Пользователь перемещается по разделам сайта внутри приложения и открывает выбранное содержимое, не покидая YC Navigator.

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
- [x] Заменить устаревший `menueng.htm` на динамическое чтение английской карты сайта CAICA (`/map_sait/?lang=en`) с построением вложенного дерева по HTML-спискам; ссылки фильтровать по HTTPS и доменам CAICA. Фактическая полнота дерева и доступность веток требуют проверки.
- [ ] Проверить доступность содержимого с Android и поведение переходов.
- [ ] Проверить, какие ссылки требуют отдельной обработки (фреймы, относительные URL, PDF, внешние ссылки).
- [x] Зафиксировать ограничения источника и выбрать безопасный способ загрузки/отображения: использовать только анонимно доступные материалы CAICA; закрытые регистрацией разделы пропускать.

### Этап 1. Каркас AIP Parser в приложении
- [x] Добавить пункт «AIP Parser» в главное меню.
- [x] Создать отдельный экран с областью просмотра.
- [x] Добавить кнопку «Меню» в левом верхнем углу.
- [x] Реализовать выдвижную левую панель.
- [x] Реализовать базовую системную навигацию и возврат из HTML/PDF. Визуальную и поведенческую проверку на устройстве ещё выполнить.

### Этап 2. Динамическая навигация CAICA
- [ ] Получать полную структуру официальной АНИ из реального каталога CAICA, включая все доступные без авторизации разделы и типы публикаций.
- [x] Переключить загрузчик навигации на английскую карту сайта CAICA (`/map_sait/?lang=en`) и динамически строить вложенное дерево из реальных HTML-ссылок; окончательная полнота дерева и публичность каждой ветки ещё проверяются.
- [ ] Представлять её в виде раскрывающегося дерева с сохранением исходной иерархии: AIP (GEN/ENR/AD), поправки AIRAC, дополнения AIP, циркуляры AIC, NOTAM и другие доступные разделы.
- [ ] Поддержать выбор раздела, переходы вперёд/назад и индикацию текущего пункта.
- [ ] Корректно обрабатывать загрузку, отсутствие сети и ошибки источника.
- [ ] Не создавать фиктивные пункты меню: отображать только обнаруженные на сайте разделы, доступные без авторизации.
- [x] Зафиксировать политику публичного доступа: не реализовывать вход, регистрацию, хранение учётных данных или сессионные cookies; закрытые разделы не запрашивать.
- [x] Ограничить переходы HTTPS-страницами CAICA и показывать отдельное сообщение для HTTP 401/403/404 вместо пустого экрана.

### Этап 3. Область просмотра
- [ ] Отображать выбранные HTML-страницы внутри AIP Parser.
- [ ] Открывать публично доступные PDF в области просмотра внутри приложения.
- [ ] Проверить масштабирование, прокрутку, поворот экрана и возврат к меню.
- [ ] Обработать относительные ссылки и переходы между страницами.
- [ ] Проверить работу на нескольких типах содержимого и в разных ветках каталога: GEN, ENR, все группы AD (книги 1/2/4), а также AIRAC amendments, AIP supplements, AIC и NOTAM. ULLI — только один из контрольных примеров, не ограничение области охвата.

### Этап 4. Проверка и стабилизация
- [ ] Проверить все основные ветки меню и глубокую вложенность, не ограничиваясь одним аэродромом.
- [x] Добавить unit-тесты парсера карты сайта: вложенность, фильтрация внешних/не-HTTPS ссылок и сохранение query-параметров PDF. Результат CI для последнего коммита ещё ожидается.
- [ ] Проверить HTML-страницы и публичные PDF из GEN, ENR, разных групп AD, а также из доступных без авторизации разделов изменений/дополнений/AIC/NOTAM.
- [ ] Убедиться, что выход из AIP Parser и системная кнопка «Назад» работают ожидаемо.
- [x] Запустить unit-тесты и сборку Android APK в GitHub Actions для коммита 93dc12c: Android build и Android update-system checks завершились успешно. Последующие изменения требуют отдельного CI-подтверждения.
- [ ] Проверить работу на устройстве и оформить результаты в этом TODO. Отдельно убедиться, что закрытые регистрацией разделы корректно пропускаются.

### Этап 5. Возможное расширение: сборка единого PDF аэродрома
Это отдельный последующий этап; он не входит в первый вариант AIP Parser.
- [ ] Составить список PDF выбранного аэродрома, например ULLI.
- [ ] Определить корректный порядок документов по структуре AIP.
- [ ] Скачать исходные PDF без преобразования страниц в изображения.
- [ ] Объединять PDF с сохранением исходного качества, текста и векторной графики.
- [ ] По возможности сохранять существующие закладки и создавать общую навигацию.
- [ ] Проверять полноту сборки, число страниц, даты/редакции и ошибки загрузки.
- [ ] Не выдавать неполный или смешанный по редакциям комплект за актуальный.

## Результаты исследования источника

- Страница legacy `eng.htm` использует устаревший HTML frameset: браузерный просмотрщик сообщает об отсутствии поддержки frames.
- Прямое получение `menueng.htm` / `menurus.htm` через доступный веб-просмотрщик не удалось; точный синтаксис команд меню и формат ссылок пока не подтверждены независимо.
- Обнаружен новый каталог CAICA: `https://aip.caica.ru/products/?lang=ru` и английская версия `https://aip.caica.ru/products/?lang=en`. Он описывает состав AIP: GEN, ENR и AD; в перечне международных аэродромов присутствует Санкт-Петербург/Пулково (ULLI), позиция 55. Каталог подтверждает наличие аэродрома в структуре AD, но не раскрывает через доступный веб-просмотрщик прямые ссылки на его страницы/PDF.
- В разделе `https://aip.caica.ru/DocAni/?lang=en` обнаружена отдельная навигация «Official Aeronautical Information»: пункт AIP и ветки AIRAC amendments, AIP supplements, AIC, NOTAM и др. Ссылка AIP ведёт на `https://aip.caica.ru/ANI_Official/Aip/?lang=en`; сам каталог документов через веб-просмотрщик недоступен, поэтому доступность без авторизации и точные дочерние URL ещё надо проверить в Android WebView.
- Для HTML-версии AIP обнаружен более конкретный адрес: `https://aip.caica.ru/ANI_Official/Aip/html/eng.htm` / `.../rus.htm`. Он согласуется с опубликованными внешними ссылками на старую HTML-навигацию CAICA. Внешние материалы также показывают типовую структуру PDF-путей внутри каталога, например `/ANI_Official/Aip/aip/enr/enr1/enr1.11.pdf`; это пример структуры ENR, а не проверенная ссылка на ULLI.
- Отдельная страница CAICA со сборниками полётной аэронавигационной информации содержит ULLI (Санкт-Петербург/Пулково), но это самостоятельный продукт и не заменяет полный AIP GEN/ENR/AD.
- Карта сайта CAICA подтверждает, что область официальной АНИ шире самого базового AIP: в ней перечислены AIP, варианты поправок AIRAC (полный комплект и отдельные книги AD), поправки к AIP, сборники данных для кодирования навигационной базы, дополнения к AIP, циркуляры АНИ, NOTAM и перечни действующих NOTAM. Это реальные отдельные ветки каталога, их нельзя терять при проектировании меню.
- Страница CAICA об объединённом пакете АНИ описывает состав публикаций: AIP, AIP AMDT/AIRAC AIP AMDT, AIP SUP, AIC, контрольные перечни и сводки. Другие сборники ЦАИ (например, маршруты ОВД, индексы, препятствия и т. п.) отмечены как отдельные документы, не входящие в объединённый пакет AIP; их следует показывать в отдельной ветке только если они доступны в пользовательском каталоге.
- В опубликованной форме заказа CAICA указано, что доступ через интернет к GEN, ENR и полному комплекту AD, действующим поправкам/дополнениям/AIC и перечням NOTAM предоставляется H24 бесплатно; отдельный индивидуальный доступ с паролем описан отдельно. Это полезный ориентир, но фактическую доступность каждого раздела без авторизации необходимо проверить прямыми анонимными запросами.
- Следующий приоритет проверки: открыть HTML AIP и каталог AIP непосредственно на Android/в обычном браузере, проверить фактическое меню и найти AD 2.1 ULLI, затем проверить реальные PDF-ссылки и их редакции. До такой проверки не менять базовый URL и не подменять меню предположительной структурой.
- Текущая ветка PR #17 уже использует `/map_sait/?lang=en` вместо legacy frameset и `menueng.htm`. Карта сайта содержит отдельные ссылки на AIP, варианты AIRAC, RNAV coding-data manuals, AIP SUP, AIC, NOTAM, Obstacles Manual и персональные папки. Однако HTML-дерево приложения пока не подтверждено на реальном Android WebView; полнота вложенности и анонимная доступность каждой ветки остаются непроверенными.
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

- **2026-12-08** — Повторно проверена английская карта сайта CAICA. Подтверждено, что она перечисляет отдельные ветки AIP, AIRAC, RNAV coding-data manuals, AIP SUP, AIC, NOTAM, Obstacles Manual и folders; извлечены точные входные URL основных веток. Веб-просмотрщик не открыл внутренние каталоги, поэтому публичность веток не подтверждена. Исправлены устаревшие заметки TODO, которые ошибочно описывали текущую реализацию как legacy frameset. Проверка Android и анонимного доступа остаётся открытой.



- **2026-12-08** — Добавлены unit-тесты парсера карты сайта: проверяются вложенные пункты, фильтрация внешних и HTTP-ссылок, а также PDF URL с query-параметрами. Парсер очищен от Android-only HTML API, чтобы логика разбора проверялась обычными JVM unit-тестами. CI для последней версии ещё выполняется.
- **2026-12-08** — Загрузчик карты сайта дополнительно защищён от перенаправлений: максимум пять переходов, каждый адрес проверяется на HTTPS и домен CAICA; обработка выполняется анонимно, без cookies. Последняя проверка Android build и update-system checks для коммита `de38d24` ещё выполняется.

- **2026-12-08** — Ветка навигации переведена с устаревшего legacy `menueng.htm` на динамическую загрузку английской карты сайта CAICA (`/map_sait/?lang=en`). Парсер сохраняет вложенность HTML-списков, извлекает реальные ссылки, отбрасывает внешние/не-HTTPS адреса и не создаёт фиктивные пункты. Исправлено распознавание PDF-ссылок с query-параметрами. Сборка и проверка парсера на живом Android WebView ещё требуются; полнота и публичность каждой ветки не объявляются подтверждёнными.

- **2026-12-08** — Обновлена обработка ограничений публичного доступа: WebView блокирует переходы на HTTP и внешние домены; для HTML-страниц и PDF добавлены понятные сообщения при HTTP 401/403/404 и при ответе, который не является PDF. Это не подтверждает доступность всех веток: фактическая проверка каталогов и Android-устройства остаётся открытой.

- **2026-12-08** — Зафиксирована согласованная концепция: встроенное пространство AIP Parser с динамическим деревом CAICA и просмотром выбранного содержимого. Автоматическое объединение PDF вынесено в отдельный последующий этап.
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

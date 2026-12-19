# schema-dump

schema-dump reads the schema of a live MySQL or PostgreSQL database through JDBC and writes it as one SQL file. The same schema, the same options and the same session settings give the
same bytes, so you can commit the file and review a schema change as a diff. See [Session](#session) for the settings that change the file.

The library works in two parts:

- the loader reads the catalog into a model that holds what the database says, untouched;
- the renderer writes the model as SQL and makes every choice about the file.

It is for build tools and tests that need the schema as a file: a committed snapshot to review, the input of a code generator, or a script to compare with. It needs only `java.sql`. You bring the
connection and its JDBC driver.

## Coordinates

schema-dump is published to Maven Central as `org.framefork:schema-dump`.

Gradle:

```kotlin
dependencies {
    implementation("org.framefork:schema-dump:0.3.0")
}
```

Maven:

```xml
<dependency>
    <groupId>org.framefork</groupId>
    <artifactId>schema-dump</artifactId>
    <version>0.3.0</version>
</dependency>
```

It needs Java 21 or newer. The JPMS module is `org.framefork.schema.dump`. It exports the API package `org.framefork.schema.dump` and the file format package `org.framefork.schema.dump.format`. Every
other package is internal.

## Usage

Load the model, then render it:

```java
try (Connection connection = DriverManager.getConnection(url, user, password)) {
    SchemaModel model = SchemaLoader.load(connection, LoadOptions.builder()
        .schemas("app")
        .excludes("app\\.flyway_schema_history")
        .build());
    SchemaRenderer.render(model, RenderOptions.defaults(), Path.of("src/main/sql/schema.sql"));
}
```

The loader picks the dialect from `DatabaseMetaData.getDatabaseProductName()`. `SchemaRenderer.render(model, options, path)` writes a `.<name>.partial` file next to the target and then moves it over
the target, so a failed render never leaves half a file. `SchemaRenderer.render(model, options)` returns the content as a string.

Errors:

- The loader throws `SQLException` when the database refuses a query. When the user may not read a definition that the options ask for, it throws `UnreadableDefinitionsException`, an
  `SQLException` whose `unreadableDefinitions()` lists each such object with its name, kind and the privileges it lacks, so a caller can write its own advice without parsing the message.
- The renderer throws `SchemaRenderException`, an `IllegalArgumentException`, when the options and the model do not make a file. An example is a view whose select the model does not hold, with
  the view mode `FULL`. The message names the object and what to change. When a reference points to an object that the model does not hold, or when the dependency mode `FAIL` finds dependency
  objects, `missingDependencies()` lists each unsatisfied edge as the object and its reference, so a caller can report one line per edge.

### Load options

The load options decide which objects the loader reads. They never decide how the file looks.

| Option | Default | What it does |
| --- | --- | --- |
| `schemas` | the connection's current database (MySQL) or schema (PostgreSQL) | The schemas to read. The load fails, naming them all, when a schema named here does not exist or the user cannot see it: on MySQL, a user without any privilege in a schema does not see it. |
| `includes` | every object | Regular expressions matched against the whole `schema.object`. A routine matches by its name without arguments, so a pattern takes every overload of it or none. |
| `excludes` | none | Regular expressions matched after the includes. |
| `kinds` | every kind | The object kinds to select, such as `TABLE` or `VIEW`. The loader skips the catalog queries of the kinds it leaves out. |
| `unreadableDefinitions` | `FAIL` | `FAIL` stops the load and names every object whose definition the user may not read, with the missing privilege. `SIGNATURES` keeps such an object with its signature only. |
| `dependencies` | `LOAD` | `LOAD` also reads the objects that the selected ones need, and marks them as dependencies. `IGNORE` leaves them out. |
| `extensionObjects` | `false` | PostgreSQL only: whether to read the objects that extensions own. |
| `warnings` | log through `System.Logger` | A `Consumer<LoadWarning>` that receives each warning of the load, with its kind, the schema it is about, the kind and name of the object it is about, and its message. The default logs each at `WARNING` to the logger `org.framefork.schema.dump.internal.mysql.MySqlLoader`. Only the MySQL loader warns. |
| `generatedInvisiblePrimaryKeys` | `SERVER` | MySQL only: whether the model holds the primary keys that MySQL generates, `my_row_id`, see below. `SERVER` leaves the session as the connection has it. `SHOW` and `HIDE` turn `show_gipk_in_create_table_and_information_schema` on or off for the session while the loader reads, and set it back after. |

On PostgreSQL, the kinds `EXTENSION`, `FOREIGN_DATA_WRAPPER`, `FOREIGN_SERVER`, `TRIGGER` and `RULE` select the extensions of the schemas, the triggers and rules of the tables and views
that the patterns select, and the foreign servers that their foreign tables use with the wrappers of those servers. The patterns match an extension by `schema.extension`. The loader leaves
out `plpgsql`, the servers and wrappers that an extension creates, and the user mappings.

On MySQL, the kind `TRIGGER` selects the triggers of the tables that the patterns select, and the kind `EVENT` the events, which the patterns match by `schema.event`.

A dependency is an object that a selected object needs, while the options do not select it. On PostgreSQL these are the tables, views and composite types whose rows a selected function returns, and
the domains of the loaded columns and domains. On MySQL these are the tables, views and functions that a selected view's select reads and calls, with their schemas; MySQL's
`VIEW_ROUTINE_USAGE` does not list a function of another schema that a view calls, so the loader does not see that edge. With `FUNCTION` or `PROCEDURE` but without `SCHEMA` in the kinds,
the MySQL loader still reads the schemas as dependencies, because the routines take their default collation from them.

MySQL generates an invisible primary key `my_row_id` for a table created without a primary key while `sql_generate_invisible_primary_key` is on. It shows that key in `SHOW CREATE TABLE`
and `information_schema` only while the session variable `show_gipk_in_create_table_and_information_schema` is on, and hides the table's `AUTO_INCREMENT` counter with it. The variable is on by
default. With `SERVER`, the model and the file show the keys as the server shows them to its clients; a connection can set its own value, such as with the Connector/J property
`sessionVariables=show_gipk_in_create_table_and_information_schema=OFF`. A file without a key creates the table without it, unless the server that loads the file generates it again. An
invisible column that the table's own statement creates is no generated key, and every mode shows it.

### Render options

| Option | Default | What it does |
| --- | --- | --- |
| `order` | `LOAD` | `LOAD` puts each object after the objects it needs, `CANONICAL` orders by kind and name only, see [The file](#the-file). |
| `views` | `FULL` | `NONE` leaves views and materialized views out, `SIGNATURES` writes each with a placeholder select, `FULL` writes the select the database prints. |
| `routines` | `FULL` | The same for functions, procedures and aggregates. A placeholder body fails when the routine is called. |
| `annotations` | off | Whether to write the annotation comments, see [The file](#the-file). |
| `columnAnnotations` | none | Which views get an `@column` line per column, with its type: all, none, or a predicate over the views. |
| `dependencies` | `RENDER` | `RENDER` writes the dependency objects with only what the objects that need them use. `SKIP` leaves them out. `FAIL` stops and names each with the objects that need it. |
| `stripAutoIncrement` | on | MySQL: leaves the `AUTO_INCREMENT=` counter out of every `CREATE TABLE`. |
| `stripTableOptions` | none | MySQL: the table options to leave out, by name, such as `STATS_SAMPLE_PAGES`; `true` leaves `ENGINE`, `DEFAULT CHARSET`, `COLLATE` and `ROW_FORMAT` out. |
| `definer` | `KEEP` | MySQL: the `DEFINER=` of every view, routine, trigger and event. `KEEP` writes the database's, `STRIP` leaves it out, and `definer(REWRITE, "user@host")` writes that account. |
| `storedSqlModes` | on | MySQL: every routine, trigger and event is created in the SQL mode it was created with, and an event also in its time zone. See below. |
| `mysqlProcedurePlaceholderMessage` | `body not dumped` | MySQL: the message that a procedure placeholder signals. |
| `fullAggregates` | on | PostgreSQL: every option of `CREATE AGGREGATE`, such as `FINALFUNC_EXTRA` or `HYPOTHETICAL`. Off, only the state function and type, the final function and the initial state. |
| `viewOptions` | on | PostgreSQL: the options of views, such as `security_barrier`. PostgreSQL and MySQL: with the view mode `FULL`, the `WITH CHECK OPTION` of views. |
| `sequenceOptions` | on | PostgreSQL: the `CACHE` of a sequence when it is not 1, and the name and options of an identity column's sequence. |
| `typedTables` | on | PostgreSQL: a typed table as `CREATE TABLE … OF <type>`, instead of with its columns. |
| `notNullConstraints` | on | PostgreSQL 18: the name of a `NOT NULL` constraint, when it is not the one the database would choose, and its `NO INHERIT`. |
| `foreignServerOptions` | off | PostgreSQL: the options of a foreign server, such as its host, which differ between environments. |
| `extensionVersions` | off | PostgreSQL: the installed version of an extension. Off, the target creates the version its server offers. |
| `sessionPreamble` | on | The file starts with the session settings it loads with, see below. |
| `databaseStatements` | on | MySQL: `CREATE DATABASE IF NOT EXISTS` and `ALTER DATABASE` of every schema with its defaults, and a `USE` before every view, routine, trigger and event. |
| `separateConstraints` | on | PostgreSQL: foreign keys, `NOT VALID`, `NOT ENFORCED` and duplicate constraints, and indexes and checks on the table's rows come later. Off may not load. |
| `inheritedColumns` | off | PostgreSQL: an inheritance child states the columns and constraints it inherits too. Off, it states what it changes on them; a partition states every column, without its identity. |
| `foreignTableOptions` | on | PostgreSQL: the options of a foreign table, such as `table_name`. The options of its columns are not dumped. |
| `systemObjects` | off | PostgreSQL: the file holds the dependency objects of `pg_catalog` and `information_schema`, such as `information_schema.cardinal_number`. |
| `owners` | off | PostgreSQL: the file sets the owner of each object with `ALTER … OWNER TO` after its statement. The file creates no roles, so the roles have to exist where it loads. |
| `grants` | off | PostgreSQL: `REVOKE` and `GRANT` statements at the end of the file, for how the privileges on each object and column differ from the initial ones. See below. |
| `rowLevelSecurity` | off | PostgreSQL: `ENABLE` and `FORCE ROW LEVEL SECURITY` on the tables that have it, and their policies after the functions and views. |
| `sequenceValues` | off | PostgreSQL: the file sets the value of each sequence and identity column that was used, with `SELECT pg_catalog.setval(…)`, so the next value follows the last one the source gave. |

On MySQL, the view mode `SIGNATURES` needs the column annotations above every view, because the placeholder select states no types. The renderer checks each view, so it fails only when the model holds
at least one view that the `columnAnnotations` option leaves out.

The defaults give a file of the code as the database prints it. A tool that reads the file back can choose other options. For example, jooq-schema-snapshot generates jOOQ classes from such a file. Its
snapshots have the form that these options give:

```java
RenderOptions.builder()
    .order(RenderOrder.CANONICAL)
    .fullAggregates(false)
    .viewOptions(false)
    .sequenceOptions(false)
    .typedTables(false)
    .notNullConstraints(false)
    .foreignServerOptions(false)
    .extensionVersions(false)
    .sessionPreamble(false)
    .separateConstraints(false)
    .inheritedColumns(true)
    .foreignTableOptions(false)
    .systemObjects(true)
    .owners(false)
    .grants(false)
    .rowLevelSecurity(false)
    .sequenceValues(false)
    .views(CodeMode.SIGNATURES)
    .routines(CodeMode.SIGNATURES)
    .annotations(true)
    .columnAnnotations(true)
    .definer(DefinerMode.STRIP)
    .storedSqlModes(false)
    .databaseStatements(false)
    .mysqlProcedurePlaceholderMessage("The jOOQ schema snapshot holds only the signature of this procedure")
    .build();
```

The matching load options are `unreadableDefinitions(UnreadableDefinitionMode.SIGNATURES)`, so a user without the privileges to read the code still gets the signatures, and the kinds
`SCHEMA`, `TYPE`, `DOMAIN`, `SEQUENCE`, `TABLE`, `FUNCTION`, `PROCEDURE`, `VIEW` and `MATERIALIZED_VIEW`. On MySQL, jooq-schema-snapshot also loads with `dependencies(IGNORE)` and renders
with `dependencies(DependencyRenderMode.SKIP)`, so a snapshot holds only what its options select; on PostgreSQL, it renders the dependency objects with `@not-generated`.

### Owners and privileges

The `owners`, `grants` and `rowLevelSecurity` options name roles, and the file creates none: the roles have to exist in the database that the file loads into. The `grants` option states
how the privileges differ from the ones the object has without any `GRANT` or `REVOKE`: for an object that every new database has, such as the schema `public`, its initial privileges
(`pg_init_privs`), else the default ones of its kind. It covers the privileges on an identity column's sequence too. A privilege that a role granted through a grant option is granted as
that role, with `SET ROLE`, so the role that loads the file needs to be able to set it, as a superuser can. When the schema's privileges show that such a role has no `USAGE` on
the object's schema, neither itself nor through `PUBLIC`, as when it lost it after it granted, the file grants it `USAGE` before that grant and revokes it right after, so the schema
ends with the privileges it has in the source. Without `owners`, the role that loads the file owns the objects, so a privilege
revoked from the source's owner is not revoked from it, and the privileges that the owner granted have it as their grantor.

### Serial sequences

On PostgreSQL, a `serial` column owns a sequence named `<table>_<column>_seq`. The file holds such a sequence only when it also holds, as selected objects, every table and view that has a column with
it. So the excludes or the kinds that leave out such a table also leave out its sequence, even with `SEQUENCE` in the kinds. The exception is a sequence that another object of the file
uses, such as a table whose column default borrows the sequence of a table that is left out: then the file holds the sequence, without its `OWNED BY`, so that the file loads.

## The model

`SchemaModel` holds the dialect, the schemas and the objects: one record type per kind, such as `Table`, `View`, `Routine` or `Domain`. Each object holds the definition as the database prints it, such
as MySQL's `SHOW CREATE` text, and the facts the loader extracted from it. Each object also says whether it is a dependency and whether the user could read its full definition. The model's object
order is not specified; only the renderer sorts.

A MySQL table holds its `SHOW CREATE TABLE` text, which the renderer writes, and its columns, constraints and indexes from `information_schema`: per column whether it is invisible or
auto-increment, its default and whether that is an expression, its `ON UPDATE` and its generation; per constraint its columns, and for a foreign key the referenced table and columns;
per index its columns, prefixes, expressions and order, whether it is unique, its type, visibility and comment. A generated invisible primary key is in all of these or in none of them, as
the `generatedInvisiblePrimaryKeys` load option says.

The model types are records. Any 0.x minor version may add, rename or remove a component, or add a type. If your code reads or builds a model, pin an exact version of schema-dump.

## Servers and privileges

The tests run against MySQL 8.4 and 9.7, and against PostgreSQL 17 and 18.

MySQL needs these privileges:

- `SELECT` on the tables and views of the schemas, to see them.
- `EXECUTE` on the schemas, to see their routines. `CREATE ROUTINE` or `ALTER ROUTINE` on the schema, or the global `SHOW_ROUTINE` or `SELECT`, show them too. The global
  `SELECT` does not count when a partial revoke takes it from the schema. Without any of these, MySQL shows only the routines that the user defined or holds a grant on, and the load does not fail.
  The loader then warns, also when grants on single routines show every one.
- `SHOW VIEW`, to read the select of a view.
- The global `SHOW_ROUTINE`, to read the body of a routine that the user did not create.
- `TRIGGER` on the tables, to see their triggers, and `EVENT` on the schemas, to see their events. MySQL shows a user without them none of these, and says nothing. The loader sends a warning to the
  `warnings` listener when `SHOW GRANTS` does not list them on a schema, and loads what MySQL shows. The grants of the roles that are active in the session count, by default or through
  `activate_all_roles_on_login`. A global grant counts unless a partial revoke takes it from the schema. When another role's grant on the schema lifts the revoke, `SHOW GRANTS` lists no revoke; when
  it lists both lines, which happens for a name with `_`, MySQL hides the objects, and the loader warns. Without `partial_revokes`, a grant on the schema's exact name, one without `_`, `%` or `\`,
  counts alone; without one, every grant on a pattern of schemas that matches has to carry the privilege. An escaped name such as `` `my\_db` `` is such a pattern, as MySQL uses another matching
  pattern first for a user with an active role. Under `partial_revokes`, MySQL reads `_`, `%` and `\` in a schema grant as themselves, and so does the loader. A grant on single tables does not
  count, so the warning about `TRIGGER` says how many triggers MySQL showed in the schema.

Without `SHOW VIEW` or `SHOW_ROUTINE`, the load fails by default. With `unreadableDefinitions(SIGNATURES)`, the model holds such an object with its signature only. You can also leave out the views and
routines with the `kinds` option.

PostgreSQL needs a role that can connect. The catalog shows every definition to such a role, so `unreadableDefinitions` changes nothing there. Only the value of a sequence needs privileges: the model
holds it for the sequences on which the role has `SELECT`, in schemas on which it has `USAGE`, and the `sequenceValues` option leaves the others out.

## The file

The file holds one statement per object, qualified by its schema, with a blank line between objects and a line break at the end. The `order` render option decides the order of the objects:

- `LOAD`, the default, puts every object after its schema and after the objects of the file that it needs along the model's edges (`dependsOn`). Foreign keys and the ownership of a sequence
  do not delay an object, so tables that reference each other are no cycle. Where the edges leave a choice, the objects come by kind (schemas, extensions, foreign-data wrappers, foreign
  servers, sequences, types, domains, tables, functions, procedures, views, materialized views, triggers, rules, events, policies, grants), then by schema, then by table for triggers and
  rules, then by name. A MySQL trigger also waits for the one that fires before it on its table, timing and event. Sequences come before types, because PostgreSQL refuses a sequence with
  the name of a type in its schema. When objects need each other in a cycle, the renderer fails and names the cycle.
- `CANONICAL` goes by kind (schemas, types, domains, sequences, tables, functions, procedures, views, materialized views, extensions, foreign-data wrappers, foreign servers, triggers,
  rules, events), then by schema, then by table for triggers and rules, then by name, whatever the edges say. An object's place depends only on its own kind and name, which keeps diffs between two
  dumps small.

Names compare by Unicode code point, so the order depends on no database collation.

With `sessionPreamble`, a PostgreSQL file starts with `check_function_bodies` off, `client_min_messages` at `warning` and the `search_path` of the session that loaded the model. A
MySQL file starts with `SET NAMES utf8mb4`, the foreign key checks off and the SQL mode `NO_AUTO_VALUE_ON_ZERO`, but creates each view in the SQL mode of the session that loads it;
it ends with the foreign key checks on and that session's SQL mode.

The annotations are comment lines above a statement. They carry what SQL cannot state, so the file stays valid SQL that any client loads. Each line is `-- @<name>`, then a space and the payload when
the annotation has one:

| Annotation | Above | What it says |
| --- | --- | --- |
| `@column` | a view | One line per column: its name and type in the dialect's column syntax. |
| `@no-columns` | a view | The view has no columns; it goes with the `@column` lines. |
| `@overload` | a PostgreSQL routine | Its number among the routines of its schema and name. |
| `@table` | a PostgreSQL function | The first, by the text of its arguments, of several functions of a name that return sets. |
| `@returns` | a PostgreSQL aggregate | The type it returns. |
| `@constraint` | a PostgreSQL table | A foreign key that the database made from one of a partitioned table, which no statement creates. |
| `@references` | a PostgreSQL table | The index of the referenced table that a foreign key uses, where several cover its columns. |
| `@array-type` | an object that uses arrays | The element type and the name of its array type, when the name is unusual. |
| `@not-generated` | a dependency object | The object is in the file only because a selected object needs it. |

The placeholders stand for code when the view or routine mode is `SIGNATURES`:

- A MySQL view selects `NULL AS <column>, … from DUAL where false`.
- A PostgreSQL view starts with the comment `/* body not dumped */`, then selects a typed `NULL` per column `WHERE false`.
- A MySQL function returns a subquery of two rows, which fails. A MySQL procedure signals SQLSTATE `45000` with the placeholder message.
- A PostgreSQL function or procedure raises `body not dumped` in PL/pgSQL. A signature that PL/pgSQL refuses gets the internal function `any_in`, which fails whatever it is called with. Loading it
  takes a superuser.

With the routine mode `FULL`, a MySQL routine stands in a `DELIMITER` block for the `mysql` client, and so does every trigger and event. With `storedSqlModes`, the block sets the
object's own SQL mode before its statement and the session's back after it; an event's also sets its time zone, in which the times of its schedule are:

```sql
SET @saved_sql_mode = @@SESSION.sql_mode;
SET SESSION sql_mode = 'ANSI_QUOTES,NO_BACKSLASH_ESCAPES';
DELIMITER ;;
CREATE DEFINER=`root`@`%` PROCEDURE `app`.`ansi`(…)
…
;;
DELIMITER ;
SET SESSION sql_mode = @saved_sql_mode;
```

A MySQL trigger's header comes from `information_schema.TRIGGERS`, with the schema of the trigger and of its table, and its body from `SHOW CREATE TRIGGER`. In the `LOAD` order, the
triggers of a table, timing and event come in the order in which they fire, which MySQL takes from the order of their creation.

A PostgreSQL routine body that the database keeps parsed, such as `BEGIN ATOMIC … END`, stands between `/*$body$*/` comments, so a reader finds its end without parsing it.

A reader finds the annotations and placeholders with the classes of `org.framefork.schema.dump.format`: `Annotations`, `ColumnAnnotation`, `MySqlViewPlaceholder`, `MySqlRoutinePlaceholder`,
`PostgresViewPlaceholder`, `PostgresRoutinePlaceholder` and `PostgresBodyQuote`.

### Session

The database prints parts of a definition in the settings of the session that the loader reads through, so two sessions with different settings can give different files of the same schema. To
get the same bytes from every machine, set these on the connection before the load:

- PostgreSQL `TimeZone`, which pgJDBC sets to the JVM's time zone. It changes the bounds of partitions and the `timestamptz` constants of defaults and checks.
- PostgreSQL `DateStyle`, `IntervalStyle`, `extra_float_digits` and `bytea_output`, which change how constants print, and `quote_all_identifiers`, which quotes every name.
- PostgreSQL `search_path`: names in the schemas on it print without their schema, and with `sessionPreamble` the file sets it.
- MySQL `time_zone`. It changes the constant defaults of `TIMESTAMP` columns. The file states no time zone, so a file dumped at `+02:00` and loaded at `UTC` moves such a default by two hours.
- MySQL `sql_mode` with `ANSI_QUOTES`, and `sql_quote_show_create` off, make the render fail, see the limits below.
- MySQL `show_gipk_in_create_table_and_information_schema`, see the `generatedInvisiblePrimaryKeys` load option.

### Limits

The file does not always load into an empty server, and a database that it loads into does not always hold everything the source held. These are the cases known so far; the list is not
complete.

- On PostgreSQL, the model records as edges what the catalog's `pg_depend` records, and the `LOAD` order follows them. Two objects that need each other other than through a foreign key, the
  ownership of a sequence, or an index or check that calls a function, such as a view that calls a function whose signature names the view's rows, make the render fail. The `CANONICAL` order
  follows no edges.
- PostgreSQL: an index of a partitioned table that calls a function of the table's rows is created after the partitions are attached, so the indexes of the partitions get the
  names PostgreSQL chooses.
- PostgreSQL object kinds that are not dumped, so a file whose objects use them fails to apply: collations, operators, operator classes and families outside extensions, text search
  configurations and dictionaries, and casts.
- PostgreSQL facts that are not dumped, so the database a file loads into lacks them without an error: the storage parameters of tables, a column's `STORAGE`, `COMPRESSION` and statistics
  target, `CLUSTER ON`, `REPLICA IDENTITY`, a range type's `subtype_diff` and other range options, the comments of indexes and constraints, the name of a domain's `NOT NULL` constraint on
  PostgreSQL 18, and the `WITH NO DATA` of a materialized view.
- PostgreSQL: with `separateConstraints` off, a file in the `LOAD` order may not load. A foreign key does not order its table after the one it references, so a foreign key to
  a table that comes later in the file, such as one of another schema or of a cycle, fails.
- On MySQL, a foreign key does not order its table after the one it references, so a foreign key to a table that comes later in the file fails unless `FOREIGN_KEY_CHECKS` is
  off, as `sessionPreamble` sets it.
- PostgreSQL prints the select of a view of bare `VALUES` as `FROM (VALUES …) "*VALUES*"`, and prints it as `FROM ( VALUES …)` once that select is loaded again. A file with such a view
  loads, and the database it loads into renders it with that one difference, the same meaning. From there on it renders the same however often it is loaded again.
- PostgreSQL: the options of a foreign table's columns are not dumped; the options of the foreign table itself are.
- PostgreSQL: the dependency render modes `RENDER` and `FAIL` follow only the rows that a function returns and the types of columns and domains. A view over a table that the file does
  not hold, a foreign key to such a table, or a trigger whose function the file does not hold renders without an error, fails to load, and `missingDependencies()` stays empty.
- PostgreSQL: the sequence of an identity column is not in the model, and no edge leads to it. A table whose column default takes values from such a sequence with `nextval` fails to
  load when the file does not hold the identity column's table, or creates the borrowing table first, which happens in both orders when its name sorts first.
- The file holds no user mappings, event triggers, publications or statistics objects, and no roles: the `owners`, `grants` and `rowLevelSecurity` options need the roles to exist
  where it loads. It holds no default privileges (`ALTER DEFAULT PRIVILEGES`) and no privileges on the database itself or on the objects outside the loaded schemas, apart from the foreign
  servers and wrappers. It never holds the objects that an extension
  creates, unless the `extensionObjects` load option reads them, and then they clash with the extension's own `CREATE EXTENSION`. It holds no objects outside the loaded schemas, apart from
  the dependencies and the foreign servers and wrappers that the foreign tables use.
- A MySQL routine, trigger or event loads as it did only in the SQL mode it was created with, which the file states only with `storedSqlModes`. With the routine mode `FULL`, the renderer fails
  on a MySQL routine that is not written in SQL, such as one in JavaScript.
- In the `CANONICAL` order, the MySQL triggers of a table, timing and event come by name, so a file in that order creates them in another order than they fire when their names differ in it.
- A MySQL event that a file creates runs where the event scheduler is on. The file keeps its schedule, and its status, `ENABLE` or `DISABLE`.
- A MySQL view's select is the one `information_schema.VIEWS` stores. It names a function of the view's own schema without the schema, so the view loads only after a `USE` of that schema,
  which `databaseStatements` writes.
- A MySQL column whose collation is not the default one of its character set reloads with the same character set and collation, but its table then renders with
  `CHARACTER SET x COLLATE y` on the column, where the source's `SHOW CREATE TABLE` printed only `COLLATE y`. From there on the render stays the same.
- Load a MySQL file in a session whose SQL mode has no `NO_BACKSLASH_ESCAPES`: the file creates its views in the session's SQL mode, and their selects are written with backslash
  escapes.
- A MySQL view that calls a function of a schema that the file does not hold fails to load: `VIEW_ROUTINE_USAGE` does not report such a call, so the loader cannot read the
  function as a dependency.
- MySQL shows a user the tables and views that a view's select reads only in the schemas that the user may read, so the edges of a view to other schemas can be missing. The loader
  warns when `SHOW GRANTS` does not list the global `SELECT` privilege, or lists a partial revoke of it, and the model holds the select of a view, whatever the dependency mode.
- The MySQL renderer fails with `Not a SHOW CREATE statement` on a model loaded in a session whose SQL mode has `ANSI_QUOTES`, or with `sql_quote_show_create` off, because MySQL then
  prints the names in double quotes or bare. Load the model in a session without them.
- The MySQL renderer writes the bodies of routines, triggers and events with `\n` line ends where MySQL stored `\r\n`, inside their string literals too, so a body that compares a value
  with such a literal behaves differently in the database that the file loads into.
- MySQL keeps no SQL mode of a view, but derives in it whether a computed column of the view may be null: in a strict mode it may. A file creates each view in the SQL mode of
  the session that loads it, so a view that was created in another one, such as by a `mysqldump` file in `NO_AUTO_VALUE_ON_ZERO`, loads with other nullable columns.
- A MySQL file leaves out the character set and collation that a view or routine was created with (`character_set_client`, `collation_connection`): every object is created after
  `SET NAMES utf8mb4`.

## Building from source

The build needs JDK 25; `.sdkmanrc` names the version. The golden tests start MySQL and PostgreSQL containers with Testcontainers, so they need Docker.

```shell
./gradlew build
```

The golden tests compare each rendered file with a committed file under `testing/*/src/test/resources/golden`, byte for byte. If you change the output on purpose, rewrite the golden files and review
their diff:

```shell
./gradlew :testing-schema-dump-mysql:test --rerun -Dgolden.update=true
./gradlew :testing-schema-dump-postgres:test --rerun -Dgolden.update=true
```

## License

Apache License 2.0, see [LICENSE](LICENSE).

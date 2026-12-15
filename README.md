# outtamny — Microsoft Money data export

[![Test and release package](https://github.com/lovette/outtamny/actions/workflows/release.yml/badge.svg)](https://github.com/lovette/outtamny/actions/workflows/release.yml)

`outtamny` is a Java command-line utility that reads a Microsoft Money `.mny` file and extracts its data in various formats, and can generate SQL to recreate its tables, indexes, and data in SQLite.

## Key Features

- Export transactions and account, category and payee summaries as CSV, JSON and JSONL.
- Extracts table schemas, indexes, and data as SQLite-compatible SQL in various file layouts.
- Supports password protected Money files.
- Writes output to a file, a directory, or standard output.
- Money files are opened in read-only mode, no data is changed.
- Cross-platform Java application.

## Getting Started

Start by downloading the [latest release](https://github.com/lovette/outtamny/releases) JAR file from the repo. Java 25 or later is required.

```shell
curl -L -O https://github.com/lovette/outtamny/releases/latest/download/outtamny.jar
```

The `accounts` command defaults to writing an `accounts.csv` summary with the balance for each open account, in the same directory as the Money file. The `--totals` option adds a row with the total balance across all accounts. If your Money file is [password protected](#password-protection), use one of the `--password` options to provide the password.

```shell
java -jar outtamny.jar accounts --totals /path/to/your-file.mny
```

The `ledger` command defaults to writing a set of comma-delimited transaction files, one for each open account:

```shell
java -jar outtamny.jar ledger /path/to/your-file.mny
```

Set `--account-status` to `all` to include closed accounts in the output. Use the `--out` option to specify a different location for the output files. For example, to write the ledger files to a different directory:

```shell
java -jar outtamny.jar ledger --out /path/to/existing/directory /path/to/your-file.mny
```

Set `--out` to a file path to write combined transactions for the accounts to a single file at that specific location:

```shell
java -jar outtamny.jar ledger --out /path/to/a/file.csv /path/to/your-file.mny
```

Some commands support partitions and pivots. Partitioning allows you to split output files based on a scheme, while pivoting allows you to reorganize the output based on a dimension.

Run the `categories` command with the `--by` (or `--partition-by`) option set to `account` to summarize categories by account and write one file for each account.

```shell
java -jar outtamny.jar categories --by account /path/to/your-file.mny
```

Combine the `--pivot` option with `--by` to write one file for each account that has a column for each specified dimension (e.g., `year`). (Take away the `--by` option to get a pivot summary across all accounts.)

```shell
java -jar outtamny.jar categories --by account --pivot year /path/to/your-file.mny
```

The partition and pivot for `categories` and `payees` can each be set to `none`, `account`, `year`, `month`. The `ledger` command support partitions `none` and `account`, and does not support pivots. The filenames for output files can be controlled with [filename template patterns](#filename-template-patterns).

See the [Commands](#commands) section below for a list of available commands and review each command for usage details and options.

## Commands

Use the following commands to extract data from your Money file.

| Command      | Description |
| ---          | --- |
| [`ledger`](#ledger-command)     | Export transactions as CSV, JSON and JSONL. |
| [`accounts`](#accounts-command)   | Export accounts summary as CSV, JSON and JSONL. |
| [`categories`](#categories-command) | Export categories summary as CSV, JSON and JSONL. |
| [`payees`](#payees-command)     | Export payees summary as CSV, JSON and JSONL. |
| [`schema`](#schema-command)     | Output SQL that creates Money tables, indexes and data in SQLite. |
| [`tables`](#tables-command)     | List Money database table names. |
| [`dump`](#dump-command)       | Extract raw Money table data as CSV, JSON and JSONL. |

## `ledger` command

The `ledger` command exports account transactions from a Microsoft Money file. You can filter by category, account, and other criteria. Here is an example usage:

```shell
java -jar outtamny.jar ledger --password --category expense --acct Woodgrove\ Bank\ Checking --out - --format csv sunset-sample-pwd.mny
```

```csv
num,date,payee,memo,category,amount,balance
,12/30/2001,"Opening Balance as of 12/30/2001",,,,"-76,000.00"
,12/30/2001,"Mortgage Co",,"Expense : Unassigned","-1,928.11","-77,928.11"
,01/05/2002,"The Gym",,"Expense : Bills : Health Club",-24.00,"-76,912.13"
,01/07/2002,"Auto Loan Company",,"Expense : Automobile : Car Payment",-350.00,"-77,262.13"
,01/07/2002,"The Water Company",,"Expense : Bills : Water & Sewer",-60.00,"-77,322.13"
...
```

Output format can be comma-delimited (CSV), JSON, or JSONL (JSON Lines, also called NDJSON / newline-delimited JSON).

```shell
java -jar outtamny.jar ledger --password --category expense --acct Woodgrove\ Bank\ Checking --out - --format json sunset-sample-pwd.mny
```

```json
[ {
  "num" : null,
  "date" : "12/30/2001",
  "payee" : "Opening Balance as of 12/30/2001",
  "memo" : null,
  "category" : null,
  "amount" : null,
  "balance" : "-76,000.00"
}, {
  "num" : null,
  "date" : "12/30/2001",
  "payee" : "Mortgage Co",
  "memo" : null,
  "category" : "Expense : Unassigned",
  "amount" : "-1,928.11",
  "balance" : "-77,928.11"
}, {
  "num" : null,
  "date" : "01/05/2002",
  "payee" : "The Gym",
  "memo" : null,
  "category" : "Expense : Bills : Health Club",
  "amount" : "-24.00",
  "balance" : "-76,912.13"
},
...
```

### Ledger Options

Each command has a set of options that control the export. Many options are shared between commands. The output of `--help` will show all available options for a given command.

| Option | Description |
|--------|-------------|
| `-f`, `--format=format`         | Output format. Valid values: `csv`, `json`, `jsonl`. |
| `--splits=scheme`               | Control how transaction splits are displayed. Valid values: `none`, `only`, `inline`.  Default: `inline`. |
| `--running-balance=scheme`      | Running balance calculation. Valid values: `none`, `zero`, `prior`. Defaults to `prior` for a single account or account partition; otherwise `none`. |
| `--[no-]opening-balance`        | Include account opening balance as the first transaction. Enabled by default for a single account or account partition. |
| `--prices`, `--security-prices=scheme` | Control how security price activity is displayed. Valid values: `none`, `only`, `inline`. Default: `none`. |
| `--by`, `--partition-by=scheme` | Output file partition scheme. Valid values: `none`, `account`. |

Default option values may be dependent on the output context. For example, splits and investment activity default to `inline`. Opening balance and prior running balance are enabled by default for a single account or account-partitioned output; otherwise running balance defaults to `none`.

The partition scheme determines how the output files are organized. For example, if `--partition-by=account` is used, separate files will be created for each account. Combined with `--out-template`, you can customize the file paths for each partition.

The default fields for standard accounts are: `num`, `date`, `payee`, `memo`, `category`, `amount`.
The default fields for investment accounts are: `date`, `investment`, `activity`, `quantity`, `price`, `total`.
If standard and investment accounts are mixed in the same output file, the output will include the default standard account fields.


### Output Options

Output options control where the exported data is written.

| Option | Description |
|--------|-------------|
| `-o`, `--out=DIRECTORY\|FILE\|-` | Output file, directory, or `-` for stdout. Defaults to the input file's directory; the generated filename depends on the command and output context. |
| `--out-template=pattern`         | The pattern to construct the output file path. |
| `--force`                        | Force overwrite of existing output files. |
| `--[no-]bom`                     | Include UTF-8 BOM when writing CSV files. Use `--no-bom` to disable or `--bom` to force on stdout. |

#### Filename template patterns

Output filenames can be dynamically generated with a `--out-template` pattern. The pattern can contain `{variables}` that are replaced at runtime based on the context of the command. Patterns can contain directory components as well. Some common variables are:

| Variable | Description |
| --- | --- |
| `ext` | Extension based on the output format. |
| `pivot` | Selected pivot dimension. |
| `by`, `partition` | Selected partition scheme. |
| `accountId` | Account ID. |
| `account`, `accountName` | Account name. |
| `year` | Year if partition or pivot by year. |
| `month` | Month if partition or pivot by month. |

Available template variables depend on the command and output mode. For example, `pivot` is used by `categories` and `payees`, while account-related variables are used by ledger and pivotable exports.

### Filter Options

Filters control which transactions or accounts are included in the output.

| Option | Description |
|--------|-------------|
| `--field`, `--fields=name[,name...]` | Show, add or remove output fields. Can be specified multiple times and use comma delimited values. Valid values are shown in the help output. |
| `--acct`, `--account=name[,name...]` | Limit output to given account name or id. Can be specified multiple times. Prefix with `!` to exclude accounts. |
| `--account-status=status`            | Filter accounts by status. Valid values: `all`, `open`, `closed`.  Default: `open` |
| `--account-type=type[,type...]`      | Filter accounts by type. Valid values: `asset`, `bank`, `cash`, `creditcard`, `investment`, `liability`, `loan`, `sweep`. Can be specified multiple times. Prefix with `!` to exclude accounts. |
| `--account-classification=class[,class...]`  | Filter accounts by account type classification. Valid values: `asset`, `liability`. |
| `--from`, `--since=datespec`         | Filter transactions from this date (inclusive). Format: `YYYY-MM-DD`, `YYYY-MM`, `YYYY`. |
| `--to`, `--until=datespec`           | Filter transactions up to this date (inclusive). Format: `YYYY-MM-DD`, `YYYY-MM`, `YYYY`. |
| `--in`, `--date=datespec`            | Filter transactions on this date or period. Format: `YYYY-MM-DD`, `YYYY-MM`, `YYYY`. |
| `--cat`, `--category=name[,name...]` | Limit transactions to given category and its descendents, formatted as `[[TYPE:]CATEGORY:]SUBCATEGORY`. Each level is optional if name is unique. TYPE is `income` or `expense`. Can be specified multiple times. Prefix with `!` to exclude categories. |
| `--pay`, `--payee=name[,name...]`    | Limit transactions to given payee. Can be specified multiple times. Prefix with `!` to exclude payees. |
| `--sec`, `--security=name[,name...]` | Limit transactions to given security. Can be specified multiple times. Prefix with `!` to exclude securities. |
| `--flow=flow`                        | Limit transactions to inflow/credits or outflow/debits. Valid values: `net`, `inflow`, `outflow`, `credits`, `debits`. |
| `--min-amount`, `--amount-min=amount` | Minimum absolute transaction amount (inclusive). Combine with `--flow` to limit transaction flow direction. |
| `--max-amount`, `--amount-max=amount` | Maximum absolute transaction amount (inclusive). Combine with `--flow` to limit transaction flow direction. |
| `--[no-]include-watched`          | Include the *Investments to Watch* account in the output. Default: false |
| `--[no-]favorite`                 | Include or exclude favorite accounts in the output. |
| `--[no-]retirement`               | Include or exclude retirement accounts in the output. |
| `--[no-]taxable`                  | Include or exclude taxable accounts in the output. |


### Password Options

Each command accepts various options for specifying the password for the Money data file. For more details see the [Password Protection](#password-protection) section.

### Other Options

| Option | Description |
|--------|-------------|
| `-v`, `--verbose` | Increase verbose level. |
| `-h`, `--help`    | Display command help and exit. |

### Output Fields

Each export command has a number of output fields available. Fields are customized using the `--field` option. The output of `--help` will show all available fields for the specific command. Prefix fields with `+` to append the field or `-` to remove it. A field without a prefix resets the selection. Field names can be customized using the format `field=label`. The default field set can be referenced as `default`.

## `accounts` command

The `accounts` command can list accounts, optionally filtered by account type, status, or other criteria.

```shell
java -jar outtamny.jar --password accounts --account-type bank --out - --format plain sunset-sample-pwd.mny
```

```text
"Charlie & May’s Joint Inv (Cash)"
"Charlie's 401(k) (Contributions)"
"Commodities (Cash)"
"ETF Brokerage Account (Cash)"
"Woodgrove Bank Checking"
"Woodgrove Bank Savings"
"Woodgrove Bond Account (Cash)"
"WoodGrove Finance Stock Options (Cash)"
"Woodgrove Investments (Cash)"
```

And can also output an account summary:

```shell
java -jar outtamny.jar --password accounts --account-type bank --out - --format csv sunset-sample-pwd.mny
```

```csv
account_name,account_type,status,current_balance
"Charlie & May’s Joint Inv (Cash)",Bank,open,"-10,004.15"
"Charlie's 401(k) (Contributions)",Bank,open,"13,192.68"
"Commodities (Cash)",Bank,open,255.00
"ETF Brokerage Account (Cash)",Bank,open,"2,310.00"
"Woodgrove Bank Checking",Bank,open,"22,871.06"
"Woodgrove Bank Savings",Bank,open,"22,946.30"
"Woodgrove Bond Account (Cash)",Bank,open,"-57,916.20"
"WoodGrove Finance Stock Options (Cash)",Bank,open,0.00
"Woodgrove Investments (Cash)",Bank,open,"-1,594.62"
```

### Accounts Options

The following options are available to the `accounts` command in addition to the shared [Output Options](#output-options), [Filter Options](#filter-options) and [Password Options](#password-protection).

| Option | Description |
|--------|-------------|
| `-f`, `--format=format` | Output format. Valid values: `plain`, `csv`, `json`, `jsonl`. |
| `--rollup=scheme`       | Aggregation rollup scheme. Valid values: `none`, `sweep`, `type`, `class`, `net`. Default: `sweep` |
| `--[no-]totals`         | Include grand total in the output. |

The output of `--help` will show all available options for a given command.

#### Rollup Schemes

The `--rollup` option controls how account balances are aggregated in the output. The available schemes are:

* `none` - No aggregation, show individual account balances.
* `sweep` - Aggregate investment account balance with its related cash sweep account.
* `type` - Aggregate balances by account type.
* `class` - Aggregate balances by account classification (assets and liabilities).
* `net` - A single aggregate balances, assets minus liabilities.

## `categories` command

The `categories` command can list categories, optionally filtered by account type, flow, or other criteria.

```shell
java -jar outtamny.jar --password categories --account-type \!investment --totals --out - --format csv sunset-sample-pwd.mny
```

```csv
category,amount
"Expense : Automobile : Car Payment","-8,550.00"
"Expense : Automobile : Gasoline",-426.96
"Expense : Automobile : Maintenance",-184.51
"Expense : Bills : Cable/Satellite Television","-5,814.04"
"Expense : Bills : Cellular","-6,314.79"
"Expense : Bills : Electricity","-15,750.00"
...
```

It can also pivot the output by account, year or month, showing category totals for each dimension.

```shell
java -jar outtamny.jar --password categories --account-type \!investment --totals --pivot account --out - --format csv sunset-sample-pwd.mny
```

```csv
category,"Charlie & May’s Joint Inv (Cash)","Charlie's 401(k) (Contributions)","Commodities (Cash)","Escrow Account","ETF Brokerage Account (Cash)","Home Loan","Woodgrove Bank Checking","Woodgrove Bank Credit Card","Woodgrove Bank Savings","Woodgrove Bond Account (Cash)","Woodgrove Investments (Cash)",total
"Expense : Automobile : Car Payment",,,,,,,"-8,550.00",,,,,"-8,550.00"
"Expense : Automobile : Gasoline",,,,,,,,-426.96,,,,-426.96
"Expense : Automobile : Maintenance",,,,,,,-184.51,,,,,-184.51
"Expense : Bills : Cable/Satellite Television",,,,,,,"-5,814.04",,,,,"-5,814.04"
"Expense : Bills : Cellular",,,,,,,"-6,314.79",,,,,"-6,314.79"
"Expense : Bills : Electricity",,,,,,,"-15,750.00",,,,,"-15,750.00"
...
```

### Categories Options

The following options are available to the `categories` command in addition to the shared [Output Options](#output-options), [Filter Options](#filter-options) and [Password Options](#password-protection).

| Option | Description |
|--------|-------------|
| `-f`, `--format=format`        | Output format. Valid values: `plain`, `csv`, `json`, `jsonl`. |
| `--by`, `--partition-by=scheme` | Output file partition scheme. Valid values: `none`, `account`, `year`, `month`. |
| `--pivot=scheme`         | Output pivot scheme. Valid values: `none`, `account`, `year`, `month`. |
| `--[no-]totals`          | Include grand total in the output. |

The output of `--help` will show all available options for a given command.

## `payees` command

The `payees` command can list payees, optionally filtered by category, flow, account type, or other criteria. It can also pivot the output by account, year or month, showing payee totals for each dimension.

```shell
java -jar outtamny.jar --password payees --category Expense --flow outflow --account-type \!loan,\ \!investment --totals --pivot account --out - --format csv sunset-sample-pwd.mny
```

```csv
payee,"Charlie's 401(k) (Contributions)","Escrow Account","Woodgrove Bank Checking","Woodgrove Bank Credit Card","Woodgrove Bank Savings","Woodgrove Investments (Cash)",total
"A. Datum Corporation",,,,-113.91,,,-113.91
"Adventure Works",,,"-2,768.79",-936.13,,,"-3,704.92"
"Alpine Ski House",,,-292.51,-175.14,,,-467.65
"Auto Loan Company",,,"-8,734.51",,,,"-8,734.51"
"AUTOMATIC DEPOSIT -- PAYROLL - Paycheck Taxes",,,"-84,755.25",,,,"-84,755.25"
"AUTOMATIC DEPOSIT -- PAYROLL - Paycheck Wages",,,-145.33,,,,-145.33
"Baldwin Museum of Sciences",,,,-174.50,-75.00,,-249.50
"Blue Yonder Airlines",,,,-570.47,,,-570.47
"City Power & Light",,,"-5,814.04",,,,"-5,814.04"
...
```

### Payees Options

The following options are available to the `payees` command in addition to the shared [Output Options](#output-options), [Filter Options](#filter-options) and [Password Options](#password-protection).

| Option | Description |
|--------|-------------|
| `-f`, `--format=format`        | Output format. Valid values: `plain`, `csv`, `json`, `jsonl`. |
| `--by`, `--partition-by=scheme` | Output file partition scheme. Valid values: `none`, `account`, `year`, `month`. |
| `--pivot=scheme`         | Output pivot scheme. Valid values: `none`, `account`, `year`, `month`. |
| `--[no-]totals`          | Include grand total in the output. |

The output of `--help` will show all available options for a given command.

## `schema` command

The `schema` command generates all the SQL necessary to recreate table schemas, indexes and data from a Microsoft Money file in SQLite.

Creating a SQLite database is as simple as:

```shell
java -jar outtamny.jar schema --out - src/test/resources/sunset-sample.mny | sqlite3 sample.db
```

### Schema Options

| Option | Description  |
|--------|------------- |
| `-o`, `--out=DIRECTORY\|FILE\|-` | Combined SQL file, output directory, or `-` for stdout. Defaults to the input file's directory and basename with a `.sql` extension. |
| `-s`, `--schema-out=format`      | Structure schema output format. Valid values: `combined`, `split`, `table_combined`, `table`, `none` |
| `-d`, `--data-out=format`        | Data output format. Valid values: `combined`, `split`, `table_combined`, `table`, `none` |
| `-t`, `--table=name`             | Limit output to given table. Can be specified multiple times. |
| `--money-type=type`              | Data type to store money values as. Valid values: `numeric`, `text`, `integer` |
| `--[no-]skip-empty`              | Skip empty tables. |

### Generating SQL

The `schema` command requires at minimum the Money data file path. By default, output is written as an SQL file containing the schema and data for all tables, written alongside the Money data file, using the same filename with a `.sql` extension. The `--out` option accepts a destination directory, a file path to write the combined SQL output, or `-` for standard output. The destination directory must already exist.

```shell
java -jar outtamny.jar schema ./data/finance.mny
```

### Schema Output Layouts

The output layout is set with `--schema-out` and `--data-out` options. Besides a single file with all schema SQL, you can split schema, indexes, and data into separate files or organize them per table. Using `none` for one option allows you to omit that category from the output entirely.

```shell
java -jar outtamny.jar schema --schema-out split --data-out none --out ./export ./data/finance.mny
```

Output layouts for schema and data are:

| Value | Output |
| --- | --- |
| `combined`       | Combined SQL output (default) |
| `split`          | Separate schema, index, and data output |
| `table_combined` | One combined SQL file per table |
| `table`          | Separate schema, index, and data output per table |
| `none`           | Do not write that output category |

### Schema Money Column Types

SQLite does not provide a native [fixed-precision decimal type](https://www.sqlite.org/datatype3.html). The `--money-type` option allows you to choose how to store money values. The default `numeric` option uses SQLite's `NUMERIC` affinity, which does not guarantee exact decimal arithmetic. `text` stores money values as text. `integer` stores values multiplied by 10,000 (rounded to four decimal places), so consumers must divide by 10,000 to recover the original units. Choose the representation that best fits your downstream tools.

## `tables` command

The `tables` command lists Money database table names. You can use these names with the `schema` command's `--table` option to generate SQL for specific tables.

```shell
java -jar outtamny.jar tables sunset-sample.mny
```

```text
ACCT
ADDR
ADV
ADV_SUM
AUTO
...
```

## `dump` command

The `dump` command exports raw table data as CSV, JSON, or JSONL. By default it exports the `ACCT`, `CAT`, `PAY`, and `TRN` tables; use `--table` to select tables explicitly.

```shell
java -jar outtamny.jar --password dump --table ACCT --out - --format jsonl sunset-sample-pwd.mny
```

```jsonl
{"hacct":2,"ast":1,"at":5,"szAls":null,"hacctRel":3,"szFull":"Woodgrove Investments",...}
{...}
...
```

## Password Protection

Money data files can be protected by a password. There are various ways to provide the password to `outtamny`.

| Option | Description |
|--------|-------------|
| `-p`, `--password`       | Prompt for the password for the Money data file. |
| `--password:pw=PASSWORD` | The password for the Money data file (may be visible in shell history). |
| `--password:file=FILE`   | The file containing the password for the Money data file. |
| `--password:env=ENVVAR`  | The environment variable containing the password for the Money data file. |

Use `-p` / `--password` to be prompted to enter the password:

```shell
java -jar outtamny.jar schema --password ./data/finance.mny
```

Alternatively, read the password from an environment variable:

```shell
java -jar outtamny.jar schema --password:env MNYPASSWORD ./data/finance.mny
```

Or file:

```shell
java -jar outtamny.jar schema --password:file ./secrets/mny-password.txt ./data/finance.mny
```

The final option is `--password:pw PASSWORD` which accepts a literal password on the command line. This is the least secure since it may be visible in shell history.

**Data exported to SQLite will no longer be protected by a password.** Standard public-domain SQLite does not include built-in encryption. Because SQLite stores the entire database in a single plain-text file, anyone with read access to that file can view its contents unless you use a specialized extension, a custom fork, or operating-system-level encryption.

## Limitations

Investment account valuations are calculated from the transactions and security prices recorded in the Money file. I’ve tested these calculations only against files available to me; please verify the results against your own records.

Loan balances are blank until I can confirm loan calculations are correct.

Currency conversion is not performed. Amounts are combined without converting between currencies, so valuations involving multiple currencies may be misleading.

## Troubleshooting

The Money database schema is not documented and with 3-character table names and 2-character field names is quite dense and difficult to decipher. The developers, who were coding within the constraints of the 1980's, certainly valued brevity over readability, making it challenging to understand the structure and relationships within the data. This tool performs a number of validations as the Money file is loaded. If you encounter any validation issues you can run the command with the `--on-invalid-state` option. By default, invalid model states stop processing. For diagnosis, `--on-invalid-state warn` logs validation issues and continues; `--on-invalid-state ignore` skips those checks. This option is hidden from `--help` and should be used cautiously: continuing does not guarantee complete or correct output. Write exports to a file and use `-v` to see warnings as stdout precludes the use of `-v`.

## Development

`outtamny` is compatible with **Java 25** or later. It uses **Jackcess** for reading Microsoft Money data files. **Maven** is required for building and testing. The `sqlite3` command-line tool is required to run the SQLite integration tests.

Compile, test and package a JAR containing the application and dependencies:

```shell
mvn package
```

To run the tests separately:

```shell
mvn test
```

### Dependencies

A handful of popular tools are used to maintain code quality:

- [Spotless](https://github.com/diffplug/spotless) for code formatting (Palantir style).
- [SonarQube](https://marketplace.visualstudio.com/items?itemName=SonarSource.sonarlint-vscode) for static code analysis.
- [SpotBugs](https://spotbugs.github.io/) for finding bugs.
- [NullAway](https://github.com/uber/nullaway) for nullability checks.
- [Error Prone](https://errorprone.info/) for catching common mistakes.

## Credits

I've been using Microsoft Money since version 1.0, and for a long time I've wanted a quick and easy way to export and analyze the financial data locked inside the Money database. The de facto solution has been [Sunriise](https://sunriise.sourceforge.net/), a Java tool released in 2011 to read Microsoft Money files and output records in JSON. Unfortunately, minor corruption in my Money file prevents Sunriise from reading it.

I've been writing software for decades, and if a Python port of Jackcess had existed, I would have written my own solution long ago. But learning enough Java and its ecosystem to build a tool like this held me back. Until now—you know where this is going 😁. AI helped bring `outtamny` to life. This wasn't a vibe-coding exercise; I used AI as a real-time Java tutor to work through the syntax, concepts, and patterns I needed. (It also helped write most of the Javadocs.) It has saved me countless Google searches and hours spent reading blogs and Stack Overflow questions. Plus, I've learned a bit of Java along the way.

## License

This project is distributed under the BSD 3-Clause License. See [LICENSE](LICENSE) for the full text.

[![Quality gate status](https://sonarcloud.io/api/project_badges/measure?project=CondationCMS_cms-server&metric=alert_status)](https://sonarcloud.io/summary/new_code?id=CondationCMS_cms-server)

![Maven Central Version](https://img.shields.io/maven-central/v/com.condation.cms/cms-api)

![NPM Version](https://img.shields.io/npm/v/condation-cms-ui)


# CondationCMS


CondationCMS is a fast, flexible, and developer-friendly content management system built with Java.

Content is stored in Markdown files with YAML front matter instead of a database. The file and directory structure remains transparent, easy to version with Git, and directly represents the structure of the website.

CondationCMS combines a powerful template system, a modular Java architecture, JavaScript extensions, multisite support, and an integrated management application for editors.

## Features

* **File-based content** — Manage content as Markdown files with YAML front matter
* **Developer-friendly architecture** — Extend the system using Java modules or JavaScript extensions
* **Powerful template system** — Build dynamic websites using templates, components, filters, functions, and custom tags
* **Manager application** — Create and edit content through a browser-based interface
* **Multisite support** — Run multiple independent websites on one server
* **Multilingual websites** — Build and manage sites in multiple languages
* **Hooks and events** — Customize processing and react to CMS lifecycle events
* **Integrated search and indexing** — Query and organize content efficiently
* **Media processing** — Manage and transform images and other media assets
* **Git-friendly workflow** — Version, review, and deploy content using standard Git workflows
* **Integrated caching** — Optimized content and template processing for fast page delivery

## Getting started

Getting CondationCMS running locally only requires a few steps.

### 1. Configure the Manager

Create an `.env` file in the root directory of the server installation.

Add a strong, randomly generated secret:

```env
CMS_UI_SECRET=<your-random-secret>
```

For example:

```env
CMS_UI_SECRET=xnK82mcK7I9s_K3j-L8vK9L2m_N3o_P4q_R5s_T6u_V7w_X8y_Z9a_B0c_D1e
```

The secret is used to secure the Manager application and should be unique for every installation.

### 2. Create a Manager user

Create a user with access to the Manager application:

```bash
./server.sh server add_user \
  -r=manager-users \
  -ro=manager \
  <username> \
  <password> \
  <email>
```

Replace `<username>`, `<password>`, and `<email>` with the account details you want to use.

### 3. Install the modules

The demo setup depends on additional modules. Install all available modules with:

```bash
./server.sh module get-all
```

You can skip this step when using a custom setup that does not require the demo modules.

### 4. Start the server

Start CondationCMS:

```bash
./server.sh server start
```

Once the server has started, open the website in your browser:

```text
http://localhost:2020
```

The Manager login is available at:

```text
http://localhost:2020/manager/login
```

Sign in with the Manager user created in the previous step.

### Activate site profiles

Set `profiles` at the top level of `server.toml`, before the first table.
The same list can be set at the top level of `server.yaml`.

```toml
env = "prod"
profiles = ["delivery", "authoring"]
```

Place site overrides in `hosts/<site>/profiles/<name>/site.toml` or `site.yaml`.
The server loads the site's base files, then its environment files, then each
active profile in list order. In the base and profile layers, YAML follows TOML.
In the environment layer, TOML follows YAML. If both server formats define the
profile list, the TOML entries come first. Use distinct names made from letters,
digits, dots, underscores or hyphens, beginning with a letter or digit and ending
with a character other than a dot. Names that differ only by case count as duplicates.
Each site can supply just the profile files it needs.

With profiles enabled, later scalar values win, maps merge recursively, and lists
append in source order, including duplicates. An empty list adds zero entries.
A YAML null leaves the previous value in place. If the type changes, the later
value replaces the previous one.

Restart the server after changing the active profile list. Site configuration
reloads pick up edits, additions and deletions in the active profile directories.
When a file fails to load during a reload, the server keeps its last valid values
and logs the file path. On startup, the log lists the loaded site files in order.

### Enable or disable a site

Use the ID from the site's base configuration. The commands work while the
server is running and while it is stopped.

```bash
./server.sh host list
./server.sh host disable <site-id>
./server.sh host status <site-id>
./server.sh host enable <site-id>
```

The server stores disabled IDs in `config/disabled-sites.yaml`. New sites are
enabled by default. Disabling a site on a running server stops its host: the
handler is removed (requests for its hostnames get 404), and its modules, file
watchers, index, scheduled jobs and services are released. Disabled sites are not
started at boot. `host enable` registers the site again. IPC listens on loopback only.

### Add a site without restarting the server

Place the site in `hosts/<folder>/` with a `site.toml` or `site.yaml` that
declares its ID. Alternatively, with the matching
[Git server module](https://github.com/CondationCMS/git-server-module) active,
add a repository to `config/git.yaml`. No manual clone is required.

```yaml
repos:
  - name: example-content
    site: example
    uri: https://example.org/example.git
    folder: hosts/example
    branch: main
    cron: '0 */5 * * * ?'
```

```bash
./server.sh host list
./server.sh host enable example
./server.sh host status example
```

On a running server, `host list` shows the site ID, state and source
(`local` or `git`). A new site appears as `unregistered`. Listing does not
clone repositories. The first enable waits for the checkout, checks the
site ID, themes, modules and hostname/context path, then starts the site.
Repeating the command leaves a running host and its jobs unchanged.
The CLI waits up to 30 minutes for the server reply; use
`./server.sh host --timeout <seconds> enable <site-id>` to change this (`0` = no limit).
If the wait times out, the server may still finish; check with `host status`.
With the server stopped, the CLI only manages local activation state.

Set `site: <site-id>` on each associated repository in `config/git.yaml`.
Disabling a site waits for running checkouts and blocks clones, scheduled updates
and manual checkouts. Enabling it online starts an asynchronous update.
Repositories without a site mapping continue to run independently.

### Rebuild a site's metadata indexes

With the server running, rebuild the content and collection metadata indexes
for a site after changing its index configuration:

```bash
./server.sh host reindex <site-id>
```

## Documentation

Detailed information about installing, configuring, using, and extending CondationCMS is available in the official [CondationCMS documentation](https://condation.com/documentation).

See [API activation and configuration](docs/api-module.md) for the read-only HTTP API and [core module development](modules/README.md) for the Maven build and shared Java APIs.

## License

CondationCMS is licensed under the [GNU Affero General Public License v3.0](./LICENSE).

Modules, plugins, themes, and extensions that use only the public and documented extension APIs may be distributed under a different license, including proprietary or commercial licenses.

See [LICENSE-EXCEPTION.md](./LICENSE-EXCEPTION.md) for details.

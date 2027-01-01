# CondationCMS

CondationCMS is a fast, flexible, and developer-friendly file-based content management system built with Java.

This guide helps you get your CondationCMS installation up and running in just a few steps.

## Quick Start

All commands should be executed from the root directory of your CondationCMS installation.

The Manager uses local server-side sessions. No signing secret or external service is required. Use HTTPS in production. Local HTTP requires explicit development mode. After an upgrade, restart or UI module reload, sign in again. Route the Manager and preview to the same site on the same instance.

### 1. Create a Manager user

Create a user to access the Manager application:

```bash
./server.sh server add_user \
  -r=manager-users \
  -ro=manager \
  <username> \
  <password> \
  <email>
```

Replace the placeholders with your desired account details.

### 2. Install the modules

Install all available modules, including those required by the included demo setup:

```bash
./server.sh module get-all
```

CondationCMS uses a modular architecture. When creating your own setup, you can install and activate only the modules required for your website.

### 3. Start the server

Start CondationCMS:

```bash
./server.sh server start
```

Once the server is running, open your browser:

- **Website:** http://localhost:2020
- **Manager:** http://localhost:2020/manager/login

Sign in to the Manager using the account created in step 2.

Congratulations! Your CondationCMS installation is now ready to use.

## What's next?

- Explore the included demo website.
- Create and edit content using the Manager.
- Customize templates and site configuration.
- Create your own website.
- Extend your installation with Java modules and JavaScript extensions.
- Use site profiles to configure different environments, such as dedicated authoring and delivery instances.

## Documentation & Support

Detailed information about installing, configuring, using, and extending CondationCMS is available online.

- [Official website](https://condation.com)
- [Documentation](https://condation.com/documentation)
- [GitHub repository](https://github.com/CondationCMS/cms-server)
- [Report an issue](https://github.com/CondationCMS/cms-server/issues)

## License

CondationCMS is licensed under the GNU Affero General Public License v3.0.

Modules, plugins, themes, and extensions that use only the public and documented extension APIs may be distributed under a different license, including proprietary or commercial licenses.

See `LICENSE` and `LICENSE-EXCEPTION.md` for details.

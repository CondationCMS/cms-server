export {};

declare global {
  interface Window {
    ui: {
      baseUrl: string;
      csrf: string;
      login_url: string;
      manager_url: string;
    };
    manager : {
			baseUrl: string,
			contextPath: string,
      siteId: string,
      previewUrl: string,
      commandPalette: any,
		},
    EasyMDE : any,
    Cherry: any
  }
}

declare var require: any;
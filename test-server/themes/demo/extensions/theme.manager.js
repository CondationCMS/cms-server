import { $hooks } from 'system/hooks.mjs';

$hooks.registerFilter("manager/media/forms", (mediaForms) => {
	mediaForms.registerForm("meta", {
		fields: [
			{
				type: "text",
				name: "alt",
				title: "Alt-Text"
			}
		]
	});
	return mediaForms;
})

const TextField = (overrides = {}) => ({
		type: "text",
		...overrides
	});

const TitleField = TextField({
	name: "title",
	title: "Title",
	required: true,
});
const DescriptionField = TextField({
	name: "description",
	title: "Description",
});
const PublishDateField = {
	type: "datetime",
	name: "publish_date",
	title: "Publish Date",
};
const UnPublishDateField = {
	type: "datetime",
	name: "unpublish_date",
	title: "Unpublish Date",
};


$hooks.registerFilter("system/contentTypes/register", (contentTypes) => {
	contentTypes.registerCollection({
		name: "blog",
		label: "Blog",
		api: { fields: ["title", "description", "publish_date"] },
		forms: {
			edit: {
				fields: [
					TitleField,
					DescriptionField,
					{
						type: "markdown",
						name: "content",
						title: "Content",
						height: "60vh"
					}
				]
			}
		}
	});

	contentTypes.registerCollection({
		name: "authors",
		label: "Authors",
		api: { fields: ["title", "description", "slug"] },
		forms: {
			edit: {
				fields: [
					TitleField,
					DescriptionField,
					{
						type: "text",
						name: "slug",
						title: "Slug",
						required: true
					},
					{
						type: "markdown",
						name: "content",
						title: "Content",
						height: "60vh"
					}
				]
			}
		}
	});

	contentTypes.registerPageTemplate({
		name: "StartPage",
		template: "start.html",
		api: { fields: ["title", "description", "seo.description"] },
		forms: {
			settings: {
				tabs: [
					{
						title: "References",
						fields: [
							{
								type: "reference",
								name: "linked_page",
								title: "Verlinkte Seite"
							},
							{
								type: "collection",
								name: "author",
								title: "Autor",
								options: {
									collection: "authors"
								}
							},
							{
								type: "media",
								name: "media_url",
								title: "Media"
							},
							{
								name: "object.values",
								title: "Objekt-Liste",
								type: "list",
								options: {
									nameField: "title"
								}
							}
						]
					},
					{
						title: "SEO",
						fields: [
							{
								type: "textarea",
								name: "seo.description",
								title: "Seo Beschreibung"
							}
						]
					},
					{
						title: "Different",
						fields: [
							{
								type: 'color',
								name: 'background_color',
								title: 'Background Color'
							},
							{
								type: "range",
								name: "range_test",
								title: "RangField"
							},
							{
								type: "radio",
								name: "choose_color",
								title: "Farbe wählen",
								options: {
									choices: [
										{label: "Rot", value: "red"},
										{label: "Grün", value: "green"},
										{label: "Blau", value: "blue"}
									]
								}
							},
							{
								name: "features",
								title: "Funktionen auswählen",
								type: "checkbox",
								options: {
									choices: [
										{label: "Suche", value: "search"},
										{label: "Filter", value: "filter"},
										{label: "Export", value: "export"}
									]
								}
							},
							{
								name: "taxonomy.tags",
								title: "Tags",
								type: "tags",
								options: {
									taxonomy: "tags"
								}
							}
						]
					}
				]
			},
			// override global definition of ListItemTypes
			'object.values': {
				fields: [
					TitleField,
					DescriptionField,
					{
						name: "features",
						title: "Funktionen auswählen",
						type: "select",
						options: {
							choices: [
								{label: "Suche", value: "search"},
								{label: "Filter", value: "filter"},
								{label: "Export", value: "export"}
							]
						}
					},
				]
			},
			'attributes': {
				fields: [
					{
						name: "parent.text",
						title: "Parent Text",
						type: "text"
					}
				]
			},
			'top': {
				fields: [
					{
						name: "parent.text",
						title: "Parent Text",
						type: "text"
					},
					{
						name: "description",
						title: "Description",
						type: "text"
					},
					{
						name: "count",
						type: "number",
						title: "Anzahl",
						options: {
							min: 10,
							max: 50,
							step: 1
						}
					}
				]
			}
		}
	});

	contentTypes.registerPageTemplate({
		name: "Default",
		template: "default.html",
		contentFolder: "content",
		api: { fields: ["title", "meta.*"] },
	});
	contentTypes.registerSectionEntryTemplate({
		section: "asection",
		name: "SectionEntryTemplate",
		template: "section.html",
		forms: {
			attributes: {
				fields: [
					TitleField,
					DescriptionField,
					PublishDateField,
					UnPublishDateField,
					{
						type: "list",
						name: "object.values",
						title: "Object list",
						options: {
							nameField: "title"
						}
					},
					{
						type: "text",
						name: "parent.text",
						title: "Parent Text"
					},
					{
						type: "markdown",
						name: "about",
						title: "About"
					},
					{
						type: "divider",
						title: "Additional Information"
					},
					{
						type: "markdown",
						name: "about1",
						title: "About1"
					},
					{
						type: "markdown",
						name: "about2",
						title: "About2"
					}
				]
			}
		}
	});
	contentTypes.registerSectionEntryTemplate({
		section: "vsection",
		name: "SectionEntryTemplate",
		template: "section_v.html",
		forms: {
			attributes: {
				fields: [
					TitleField,
					DescriptionField,
					PublishDateField,
					UnPublishDateField,
					{
						type: "list",
						name: "object.values",
						title: "Object list",
						options: {
							nameField: "title"
						}
					},
					{
						type: "text",
						name: "parent.text",
						title: "Parent Text"
					},
					{
						type: "markdown",
						name: "about",
						title: "About"
					},
					{
						type: "divider",
						title: "Additional Information"
					},
					{
						type: "markdown",
						name: "about1",
						title: "About1"
					},
					{
						type: "markdown",
						name: "about2",
						title: "About2"
					}
				]
			}
		}
	});

	/*
	 global definition if ListItemTypes
	 */
	contentTypes.registerListItemType({
		name: "object.values",
		form: {
			fields: [
				{
					name: "name",
					title: "Name",
					type: "text"
				},
				{
					name: "description",
					title: "Description",
					type: "text"
				}
			]
		}
	});

	return contentTypes;
})

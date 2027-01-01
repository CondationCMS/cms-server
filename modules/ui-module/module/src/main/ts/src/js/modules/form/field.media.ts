/*-
 * #%L
 * UI Module
 * %%
 * Copyright (C) 2023 - 2026 CondationCMS
 * %%
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 * 
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 * 
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 * #L%
 */
import { createID } from "@cms/modules/form/utils.js";
import { i18n } from "@cms/modules/localization.js"
import { uploadFileWithProgress } from "@cms/modules/upload.js";
import { openMediaBrowser } from "@cms/modules/media/mediabrowser.js";
import { FieldOptions, FormContext, FormField } from "@cms/modules/form/forms.js";
import { patchPathWithContext } from "@cms/js/manager-globals";

export interface MediaFieldOptions extends FieldOptions {
}

const createMediaField = (options: MediaFieldOptions, value : string = '') => {
	const id = createID();
	const key = "field." + options.name;
	const title = i18n.t(key, options.title);
	var previewUrl = value;
	if (value && value != '') {
		previewUrl = patchPathWithContext("/assets/" + value)
	} else {
		previewUrl = "https://placehold.co/100x100"
	}

	return `
		<div class=" cms-form-field" data-cms-form-field-type="media" data-field-id="${id}">
			<div class="d-flex align-items-start">
				<div class="cms-media-preview flex-shrink-0-11 me-3">
					<img src="${previewUrl}" alt="Image preview" class="cms-media-image">
				</div>
				<div class="d-flex flex-column" style="flex-grow:1;">
					<label class="cms-drop-zone">
						<div><i class="bi bi-upload me-2"></i><span cms-i18n-key="${key}">${title}</span></div>
						<input type="file" name=${options.name} accept="image/*" class="d-none cms-media-input">
						<input type="text" name=${options.name} class="d-none cms-media-input-value" value="${value}">
					</label>
					<button type="button" class="btn btn-outline-primary mt-2 cms-media-button">
						<i class="bi bi-images me-1"></i> MediaManager
					</button>
				</div>
			</div>
		</div>
	`;
};

const getData = (context : FormContext) => {
	const data : any= {};
	
	if (!context.formElement) {
		return data;
	}

	context.formElement.querySelectorAll("[data-cms-form-field-type='media']").forEach(wrapper => {
		const input = wrapper.querySelector(".cms-media-input-value") as HTMLInputElement;
		if (input) {
			data[input.name] = {
				type: 'media',
				value: input.value
			};
		}
	});
	return data;
};

const init = (context : FormContext) => {
	if (!context.formElement) {
		return;
	}

	context.formElement.querySelectorAll("[data-cms-form-field-type='media']").forEach(wrapper => {
		const dropZone = wrapper.querySelector(".cms-drop-zone");
		const input = wrapper.querySelector(".cms-media-input") as HTMLInputElement;
		const preview = wrapper.querySelector(".cms-media-image") as HTMLImageElement;
		const openMediaManager = wrapper.querySelector(".cms-media-button") as HTMLButtonElement;

		if (!input || !dropZone || !preview || !openMediaManager) return;

		// Handle file drop
		dropZone.addEventListener("dragover", (e : any) => {
			e.preventDefault();
			e.stopPropagation();
			dropZone.classList.add("drag-over");
		});

		dropZone.addEventListener("dragleave", (e : any) => {
			e.preventDefault();
			e.stopPropagation();
			dropZone.classList.remove("drag-over");
		});
		dropZone.addEventListener("drop", (e : any) => {
			e.preventDefault();
			e.stopPropagation();
			dropZone.classList.remove("drag-over");
			if (e.dataTransfer.files.length > 0) {
				input.files = e.dataTransfer.files;
				preview.src = URL.createObjectURL(e.dataTransfer.files[0]);
				var file = e.dataTransfer.files[0]
				handleUpload(wrapper, file);
			}
		});

		// Handle click to open file chooser
		//dropZone.addEventListener("click", () => input.click());

		// Handle file selection
		input.addEventListener("change", (e: Event) => {
			if (e.target === null) {
				return;
			}
			var inputElement = e.target as HTMLInputElement;
			if (inputElement.files == null) {
				return;
			}
			const file = inputElement.files[0];
			if (file) {
				preview.src = URL.createObjectURL(file);
				handleUpload(wrapper, file);
			}
		});

			// Handle MediaManager button robust: remove old handler, use onclick
			openMediaManager.onclick = null;
			openMediaManager.onclick = () => {
				openMediaBrowser({
					type: "assets",
					filter : (file : any) => {
						return file.media || file.directory;
					},
					onSelect: (file : any) => {
						const preview = wrapper.querySelector(".cms-media-image") as HTMLImageElement;
						const inputValue = wrapper.querySelector(".cms-media-input-value") as HTMLInputElement;
						if (file && file.uri) {
							var value = file.uri; // Use the file's URI
							if (file.uri.startsWith("/")) {
								value = file.uri.substring(1); // Remove leading slash if present
							}
							inputValue.value = value; // Set the input value to the selected file's name

							var previewUrl = value;
							if (value && value != '') {
								previewUrl = patchPathWithContext("/assets/" + value)
							} else {
								previewUrl = "https://placehold.co/100x100"
							}
							preview.src = previewUrl; // Update the preview image
						}
					}
				});
			};
	});
};

const handleUpload = (wrapper : any, file : any) => {
	const inputValue = wrapper.querySelector(".cms-media-input-value");
	uploadFileWithProgress({
		uploadEndpoint: window.manager.baseUrl + "/upload2",
		file: file,
		uri: "not relevant for media fields",
		onProgress: (percent: number) => {
			console.log(`Upload progress: ${percent}%`);
		},
		onSuccess: (data: any) => {
			if (data.filename) {
				inputValue.value = data.filename; // Set the input value to the uploaded file's name
			}
		},
		onError: (error: any) => {
			console.error("Upload failed:", error);
		}
	});
}

export const MediaField = {
	markup: createMediaField,
	init: init,
	data: getData
} as FormField;

import { $hooks } from 'system/hooks.mjs';
import { UTF_8 } from 'system/charsets.mjs';
import { $features, AuthFeature } from 'system/features.mjs';


$hooks.registerAction("system/server/http/route", ({httpRoutes}) => {
	httpRoutes.add(
			"GET",
			"/ext-route",
			(request, response) => {
				response.write("Hello from an extension", UTF_8)
				return true
			}
	)
	return null
})

$hooks.registerAction("system/server/api/route", ({apiRoutes}) => {
	apiRoutes.add("GET", "/ext-route", (request, response) => {
		response.write("Hello from a JavaScript API route", UTF_8)
		return true
	})
	apiRoutes.add("GET", "/ext-route/private", (request, response) => {
		const username = $features.get(AuthFeature)?.username() ?? ""
		response.write(username, UTF_8)
		return true
	})
	return null
})

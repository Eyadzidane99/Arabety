import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const cors = { "Content-Type": "application/json" };

Deno.serve(async (request) => {
  if (request.method !== "POST") return new Response("Method not allowed", { status: 405 });
  const authorization = request.headers.get("Authorization");
  if (!authorization) return new Response(JSON.stringify({ error: "Unauthorized" }), { status: 401, headers: cors });

  const supabase = createClient(
    Deno.env.get("SUPABASE_URL")!,
    Deno.env.get("SUPABASE_ANON_KEY")!,
    { global: { headers: { Authorization: authorization } } },
  );

  const body = await request.json();
  const rpc = body.specializationId ? "admin_review_specialization" : "admin_review_workshop";
  const params = body.specializationId
    ? {
        p_workshop_id: body.workshopId,
        p_specialization_id: body.specializationId,
        p_status: body.status,
        p_reason: body.reason ?? null,
      }
    : { p_workshop_id: body.workshopId, p_status: body.status, p_reason: body.reason ?? null };
  const { data, error } = await supabase.rpc(rpc, params);
  return new Response(JSON.stringify(error ? { error: error.message } : { data }), {
    status: error ? 400 : 200,
    headers: cors,
  });
});


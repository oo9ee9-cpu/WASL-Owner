import { createClient } from "npm:@supabase/supabase-js@2";
const cors={"Access-Control-Allow-Origin":"*","Access-Control-Allow-Headers":"authorization, apikey, content-type","Access-Control-Allow-Methods":"POST, OPTIONS","Content-Type":"application/json"};
const reply=(body:any,status=200)=>new Response(JSON.stringify(body),{status,headers:cors});
Deno.serve(async(req)=>{
 if(req.method==="OPTIONS") return new Response("ok",{headers:cors});
 if(req.method!=="POST") return reply({error:"Method not allowed"},405);
 const token=(req.headers.get("Authorization")??"").replace(/^Bearer\s+/i,"");
 const url=Deno.env.get("SUPABASE_URL")!, service=Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!, anon=Deno.env.get("SUPABASE_ANON_KEY")??Deno.env.get("SUPABASE_PUBLISHABLE_KEY")!;
 if(!token) return reply({error:"Authentication required"},401);
 const auth=createClient(url,service,{auth:{persistSession:false}});
 const {data:u,error:ae}=await auth.auth.getUser(token);
 if(ae||!u.user) return reply({error:"Invalid session"},401);
 const db=createClient(url,service,{auth:{persistSession:false}});
 const {data:isOwner,error:re}=await db.rpc("wasl_owner_is_owner",{p_user_id:u.user.id});
 if(re) { console.error("owner role lookup failed",re); return reply({error:"تعذر التحقق من صلاحية المالك",detail:re.message},500); }
 if(isOwner!==true) return reply({error:"ليس لديك صلاحية المالك"},403);
 let p:any={}; try{p=await req.json()}catch{return reply({error:"Invalid JSON"},400)}
 const audit=async(action:string,target:string|null,details:any={})=>db.schema("private").from("wasl_moderation_audit").insert({actor_id:u.user.id,action,target_user_id:target,details});
 try {
  if(p.action==="users_search"){
   const q=String(p.query??"").trim().slice(0,100);
   const {data:authPage,error:authError}=await db.auth.admin.listUsers({page:1,perPage:1000});
   if(authError) throw authError;
   const authUsers=authPage?.users??[];
   const emailMatches=q?authUsers.filter(x=>(x.email??"").toLowerCase().includes(q.toLowerCase())||(x.phone??"").includes(q)).map(x=>x.id):[];
   const filter=q?"username.ilike.%"+q+"%,full_name.ilike.%"+q+"%,public_id.ilike.%"+q+"%":"id.not.is.null";
   let profileQuery=db.from("profiles").select("id,username,full_name,avatar_url,public_id,is_verified,is_deactivated,created_at").order("created_at",{ascending:false}).limit(100);
   if(q) profileQuery=profileQuery.or(filter);
   const {data:matchedProfiles,error}=await profileQuery;
   if(error) throw error;
   let profiles=matchedProfiles??[];
   if(emailMatches.length){const {data:byEmail,error:e}=await db.from("profiles").select("id,username,full_name,avatar_url,public_id,is_verified,is_deactivated,created_at").in("id",emailMatches).limit(100);if(e)throw e;profiles=[...new Map([...profiles,...(byEmail??[])].map(x=>[x.id,x])).values()];}
   const ids=profiles.map(x=>x.id);
   const [{data:controls},{data:devices}]=await Promise.all([
    ids.length?db.schema("private").from("wasl_user_controls").select("*").in("user_id",ids):Promise.resolve({data:[]}),
    ids.length?db.from("user_devices").select("user_id,device_name,platform,last_seen_at").in("user_id",ids).order("last_seen_at",{ascending:false}):Promise.resolve({data:[]})
   ]);
   const authMap=new Map(authUsers.map(x=>[x.id,x]));
   return reply({users:profiles.map(x=>({...x,email:authMap.get(x.id)?.email,phone:authMap.get(x.id)?.phone,control:(controls??[]).find(c=>c.user_id===x.id)??null,device:(devices??[]).find(d=>d.user_id===x.id)??null}))});
  }
  if(p.action==="user_action"){
   const id=String(p.user_id??""),act=String(p.operation??"");
   if(!id) return reply({error:"Missing user id"},400);
   if(id===u.user.id && ["ban","delete","moderator"].includes(act)) return reply({error:"لا يمكن تنفيذ الإجراء على حساب المالك"},400);
   if(act==="verify"){const {error}=await db.from("profiles").update({is_verified:!!p.enabled}).eq("id",id);if(error)throw error;}
   else if(act==="ban"||act==="mute"){
    const until=p.duration==="hour"?new Date(Date.now()+3600000).toISOString():p.duration==="day"?new Date(Date.now()+86400000).toISOString():p.duration==="week"?new Date(Date.now()+604800000).toISOString():null;
    const vals=act==="ban"?{ban_until:until,ban_reason:String(p.reason??"").slice(0,500),is_permanently_banned:!until}:{is_muted:true,mute_until:until,mute_reason:String(p.reason??"").slice(0,500)};
    const {error}=await db.schema("private").from("wasl_user_controls").upsert({user_id:id,...vals,updated_by:u.user.id,updated_at:new Date().toISOString()});if(error)throw error;
   } else if(act==="unban"||act==="unmute"){
    const vals=act==="unban"?{ban_until:null,ban_reason:null,is_permanently_banned:false}:{is_muted:false,mute_until:null,mute_reason:null};
    const {error}=await db.schema("private").from("wasl_user_controls").upsert({user_id:id,...vals,updated_by:u.user.id,updated_at:new Date().toISOString()});if(error)throw error;
   } else if(act==="moderator"){
    const {data:existingAdmin,error:existingError}=await db.schema("private").from("wasl_owner_admins").select("role").eq("user_id",id).maybeSingle();
    if(existingError) throw existingError;
    if(existingAdmin?.role==="owner") return reply({error:"لا يمكن تغيير صلاحية مالك آخر"},403);
    if(p.enabled){const {error}=await db.schema("private").from("wasl_owner_admins").upsert({user_id:id,role:"moderator"});if(error)throw error;}
    else {const {error}=await db.schema("private").from("wasl_owner_admins").delete().eq("user_id",id).neq("role","owner");if(error)throw error;}
   } else if(act==="delete"){const {error}=await db.auth.admin.deleteUser(id);if(error)throw error;}
   else return reply({error:"Unsupported operation"},400);
   await audit("user_"+act,id,{duration:p.duration,reason:p.reason,enabled:p.enabled});return reply({ok:true});
  }
  if(p.action==="reports_list"){
   const {data,error}=await db.from("post_reports").select("*,posts(id,user_id,content,media_urls,created_at)").eq("status","open").order("created_at",{ascending:false}).limit(200);
   if(error)throw error;return reply({reports:data??[]});
  }
  if(p.action==="report_action"){
   const id=String(p.report_id??""),op=String(p.operation??"");
   const {data:report,error}=await db.from("post_reports").select("id,post_id,reason,details").eq("id",id).maybeSingle();
   if(error)throw error;if(!report)return reply({error:"Report not found"},404);
   if(op==="delete_post"&&report.post_id){const {error:e}=await db.from("posts").delete().eq("id",report.post_id);if(e)throw e;}
   if(op==="ban_user"&&report.post_id){const {data:post}=await db.from("posts").select("user_id").eq("id",report.post_id).maybeSingle();if(post?.user_id){const {error:e}=await db.schema("private").from("wasl_user_controls").upsert({user_id:post.user_id,is_permanently_banned:true,ban_reason:String(p.reason??report.reason??"مخالفة"),updated_by:u.user.id});if(e)throw e;}}
   if(op==="warn_user"&&report.post_id){const {data:post}=await db.from("posts").select("user_id").eq("id",report.post_id).maybeSingle();if(post?.user_id){const {error:e}=await db.from("notifications").insert({user_id:post.user_id,actor_id:u.user.id,kind:"announcement",payload:{title:"تنبيه من إدارة WASL",body:"تم استلام بلاغ يتعلق بأحد أنشطتك. يرجى مراجعة إرشادات المجتمع.",category:"warning",source:"WASL_OWNER"}});if(e)throw e;}}
   if(!["resolve","delete_post","ban_user","warn_user"].includes(op)) return reply({error:"Unsupported report action"},400);
   const {error:e}=await db.from("post_reports").update({status:"resolved",reviewed_by:u.user.id,reviewed_at:new Date().toISOString(),resolution_note:op}).eq("id",id);if(e)throw e;
   await audit("report_"+op,null,{report_id:id});return reply({ok:true});
  }
  if(p.action==="broadcast_send"){
   const title=String(p.title??"").trim().slice(0,160), body=String(p.body??"").trim().slice(0,4000);
   const kind=String(p.kind??"announcement");
   const target=String(p.target??"all");
   if(title.length<1||body.length<1) return reply({error:"العنوان ونص الرسالة مطلوبان"},400);
   if(!["announcement","update","warning","maintenance"].includes(kind)) return reply({error:"نوع الرسالة غير صالح"},400);
   let ids:string[]=[];
   if(target==="selected" && Array.isArray(p.user_ids)){
    ids=[...new Set(p.user_ids.map((x:any)=>String(x)).filter((x:string)=>/^[0-9a-f-]{36}$/i.test(x)))].slice(0,500);
   } else {
    const {data:profiles,error}=await db.from("profiles").select("id").limit(10000);
    if(error) throw error;
    ids=(profiles??[]).map((x:any)=>x.id);
   }
   if(ids.length===0) return reply({error:"لا توجد حسابات مستهدفة"},400);
   const rows=ids.map((id:string)=>({user_id:id,actor_id:u.user.id,kind:"announcement",payload:{title,body,category:kind,source:"WASL_OWNER"}}));
   for(let i=0;i<rows.length;i+=500){const {error}=await db.from("notifications").insert(rows.slice(i,i+500));if(error)throw error;}
   const {data:record,error:re}=await db.schema("private").from("wasl_owner_broadcasts").insert({title,body,kind,target:target==="selected"?"personal":"all",sent_by:u.user.id,recipients_count:ids.length}).select("id,title,kind,recipients_count,created_at").single();
   if(re) throw re;
   await audit("broadcast_send",null,{broadcast_id:record.id,recipients:ids.length,kind});
   return reply({ok:true,broadcast:record});
  }
  if(p.action==="broadcast_history"){
   const {data,error}=await db.schema("private").from("wasl_owner_broadcasts").select("id,title,body,kind,target,recipients_count,created_at").order("created_at",{ascending:false}).limit(100);
   if(error)throw error;return reply({broadcasts:data??[]});
  }
  if(p.action==="audit_list"){
   const {data,error}=await db.schema("private").from("wasl_moderation_audit").select("id,actor_id,action,target_user_id,target_content_id,details,created_at").order("created_at",{ascending:false}).limit(200);
   if(error) throw error;
   return reply({audit:data??[]});
  }
  if(p.action==="verification_list"){
   const {data,error}=await db.from("verification_requests").select("id,user_id,full_name,reason,link,status,created_at").eq("status","pending").order("created_at",{ascending:false}).limit(200);
   if(error) throw error;
   const ids=(data??[]).map((x:any)=>x.user_id).filter(Boolean);
   const {data:profiles,error:pe}=ids.length?await db.from("profiles").select("id,username,avatar_url,is_verified").in("id",ids):{data:[],error:null};
   if(pe) throw pe;
   const profileMap=new Map((profiles??[]).map((x:any)=>[x.id,x]));
   return reply({requests:(data??[]).map((x:any)=>({...x,username:profileMap.get(x.user_id)?.username??"",avatar_url:profileMap.get(x.user_id)?.avatar_url??null}))});
  }
  if(p.action==="verification_action"){
   const id=String(p.request_id??""), decision=String(p.decision??"");
   if(!id||!["approve","reject"].includes(decision)) return reply({error:"طلب أو قرار غير صالح"},400);
   const {data:req,error:re}=await db.from("verification_requests").select("id,user_id,status").eq("id",id).maybeSingle();
   if(re) throw re; if(!req) return reply({error:"طلب التوثيق غير موجود"},404);
   if(req.status!=="pending") return reply({error:"تمت مراجعة هذا الطلب مسبقاً"},409);
   if(decision==="approve"){
    const {error:e}=await db.from("profiles").update({is_verified:true}).eq("id",req.user_id); if(e) throw e;
   }
   const note=decision==="reject"?String(p.reason??"").slice(0,500):"approved";
   const {error:e}=await db.from("verification_requests").update({status:decision==="approve"?"approved":"rejected"}).eq("id",id);
   if(e) throw e;
   await audit("verification_"+decision,req.user_id,{request_id:id,reason:note});
   return reply({ok:true});
  }
  if(p.action==="security_events"){
   const {data,error}=await db.from("security_events").select("id,user_id,event_type,details,created_at").order("created_at",{ascending:false}).limit(200);
   if(error) throw error;
   return reply({events:data??[]});
  }
  if(p.action==="banned_words_list"){const {data,error}=await db.schema("private").from("wasl_banned_words").select("*").order("created_at",{ascending:false});if(error)throw error;return reply({words:data??[]});}
  if(p.action==="banned_word_add"){
   const word=String(p.word??"").trim().toLocaleLowerCase();if(word.length<2||word.length>80)return reply({error:"طول الكلمة غير صالح"},400);
   const {error}=await db.schema("private").from("wasl_banned_words").upsert({word,is_active:true,created_by:u.user.id},{onConflict:"word"});if(error)throw error;
   await audit("banned_word_add",null,{word});return reply({ok:true});
  }
  if(p.action==="banned_word_toggle"){
   const id=String(p.id??""); if(!id) return reply({error:"Missing word id"},400);
   const {error}=await db.schema("private").from("wasl_banned_words").update({is_active:!!p.enabled}).eq("id",id);
   if(error) throw error;
   await audit("banned_word_toggle",null,{id,enabled:!!p.enabled});
   return reply({ok:true});
  }
  if(p.action==="banned_word_remove"){const {error}=await db.schema("private").from("wasl_banned_words").delete().eq("id",p.id);if(error)throw error;await audit("banned_word_remove",null,{id:p.id});return reply({ok:true});}
  return reply({error:"Unknown action"},400);
 }catch(e){
  console.error("WASL_OWNER_ADMIN_ERROR", e);
  const detail = e instanceof Error ? e.message : String(e);
  return reply({error:"تعذر تنفيذ العملية الإدارية",detail},500);
 }
});
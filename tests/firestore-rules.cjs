const fs = require("node:fs");
const {initializeTestEnvironment,assertSucceeds,assertFails} = require("@firebase/rules-unit-testing");
const {doc,setDoc,getDoc,deleteDoc,serverTimestamp,collection,getDocs,writeBatch} = require("firebase/firestore");
(async()=>{
 const env=await initializeTestEnvironment({projectId:"demo-wearwise",firestore:{rules:fs.readFileSync("firebase/firestore.rules","utf8")}});
 try{
  const alice=env.authenticatedContext("alice",{email_verified:true}).firestore();
  const bob=env.authenticatedContext("bob",{email_verified:true}).firestore();
  const unverified=env.authenticatedContext("alice",{email_verified:false}).firestore();
  const guest=env.unauthenticatedContext().firestore();
  const path="users/alice/devices/device-one";
  const record=path+"/records/garments_1";
  const data={kind:"garments",values:{id:"1",profile_id:"1",name:"Shirt",category:"Top",color:"Olive",pattern:"Solid",created:"1"},updatedAt:serverTimestamp()};
  const batch=writeBatch(alice);
  batch.set(doc(alice,path),{schema:1,recordCount:1,syncedAt:serverTimestamp()});
  batch.set(doc(alice,record),data);
  await assertSucceeds(batch.commit());
  await assertSucceeds(getDoc(doc(alice,record)));
  await assertSucceeds(getDocs(collection(alice,path+"/records")));
  await assertFails(getDoc(doc(bob,record)));
  await assertFails(getDoc(doc(guest,record)));
  await assertFails(getDoc(doc(unverified,record)));
  await assertFails(setDoc(doc(bob,record),data));
  await assertFails(setDoc(doc(alice,record),{...data,values:{...data.values,photo:"private/local/path"}}));
  await assertFails(setDoc(doc(alice,record),{...data,kind:"invalid"}));
  await assertFails(setDoc(doc(alice,path),{schema:1,recordCount:401,syncedAt:serverTimestamp()}));
  await assertSucceeds(setDoc(doc(alice,path+"/records/wishlist_1"),{kind:"wishlist",values:{id:"1",profile_id:"1",title:"Shoes",retailer:"Amazon",url:"https://www.amazon.in/dp/example",price_paise:"19999",purchased:"0",created:"1"},updatedAt:serverTimestamp()}));
  await assertFails(getDoc(doc(bob,path+"/records/wishlist_1")));
  await assertFails(deleteDoc(doc(bob,record)));
  await assertSucceeds(deleteDoc(doc(alice,record)));
  await env.withSecurityRulesDisabled(async ctx=>{await setDoc(doc(ctx.firestore(),"releases/android"),{channel:"stable",versionCode:501});});
  await assertSucceeds(getDoc(doc(guest,"releases/android")));
  await assertFails(getDocs(collection(guest,"releases")));
  await assertFails(setDoc(doc(alice,"releases/android"),{versionCode:999}));
  await assertFails(deleteDoc(doc(alice,"releases/android")));
  console.log("PASS: verified owner-only sync, cross-account denial, photo path rejection, invalid record rejection, owner deletion");
 } finally {await env.cleanup();}
})().catch(e=>{console.error(e);process.exitCode=1;});

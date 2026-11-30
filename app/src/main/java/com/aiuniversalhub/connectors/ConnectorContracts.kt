package com.aiuniversalhub.connectors

/** Provider-neutral contracts; real account access is added through OAuth/API credentials. */
interface CloudStorageConnector {
    val providerId:String
    fun accountLabel():String
    fun listFiles(folderId:String?=null):List<CloudFile>
    fun upload(localPath:String,remoteFolderId:String?=null):CloudFile
    fun download(fileId:String,destinationPath:String):String
}
data class CloudFile(val id:String,val name:String,val mimeType:String,val sizeBytes:Long,val modifiedAt:Long)
interface MailConnector {
    val accountLabel:String
    fun fetchUnread(limit:Int=25):List<MailItem>
    fun markProcessed(messageId:String)
}
data class MailItem(val id:String,val sender:String,val subject:String,val text:String,val attachmentNames:List<String>)
interface WebsiteConnector {
    val siteLabel:String
    fun inspect():SiteSnapshot
    fun stageChange(path:String,content:String):String
    fun publish(changeId:String):PublishResult
}
data class SiteSnapshot(val title:String,val url:String,val technologies:List<String>,val writable:Boolean)
data class PublishResult(val published:Boolean,val message:String)

object ExternalActionPolicy {
    fun requiresConfirmation(action:String):Boolean = listOf("publish","delete","payment","purchase","send_email","change_permissions","execute_shell","overwrite").any { action.contains(it,true) }
    fun validateHttps(url:String) {
        val value = url.trim()
        val isLocalHttp = value.startsWith("http://localhost", true) || value.startsWith("http://127.0.0.1", true) || value.startsWith("http://10.0.2.2", true)
        require(value.startsWith("https://", true) || isLocalHttp) { "الاتصال الخارجي يجب أن يستخدم HTTPS؛ يسمح بـ HTTP للمضيف المحلي فقط" }
    }
}
